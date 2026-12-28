package com.yrootlab.onmaru.testing.postgres;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.flywaydb.core.Flyway;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.DriverManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Only disposable Testcontainers databases are accepted; no external JDBC URL. */
@EnabledIfEnvironmentVariable(named = "ONMARU_DB_DOCS_OUTPUT", matches = ".+")
class DatabaseDocumentationTests {
    @Test void exportCleanSchemaAndValidatePreviousUpgrade() throws Exception {
        String url = SharedPostgresFixture.isolatedDatabaseUrl();
        var flyway = Flyway.configure().dataSource(url, "onmaru_test", "onmaru_test")
                .locations("classpath:db/migration/baseline").load();
        flyway.validate();
        var snapshot = new TreeMap<String,Object>();
        try (var c = DriverManager.getConnection(url, "onmaru_test", "onmaru_test")) {
            // pg_get_constraintdef renders timestamptz literals in session time zone.
            // Canonicalize the catalog session, not the schema or migration bytes.
            try (var settings=c.createStatement()) {
                settings.execute("SET TIME ZONE 'UTC'");
                settings.execute("SET DateStyle TO 'ISO, YMD'");
            }
            var queries = new LinkedHashMap<String,String>();
            queries.put("columns", "SELECT table_schema, table_name, column_name, ordinal_position, data_type, udt_name, is_nullable, column_default FROM information_schema.columns WHERE table_schema IN ('onmaru','onmaru_registry') ORDER BY table_schema,table_name,ordinal_position");
            queries.put("tables", "SELECT table_schema,table_name,table_type FROM information_schema.tables WHERE table_schema IN ('onmaru','onmaru_registry') ORDER BY table_schema,table_name");
            queries.put("constraints", "SELECT n.nspname AS schema_name,t.relname AS table_name,c.conname AS name,c.contype AS kind,pg_get_constraintdef(c.oid,true) AS definition,COALESCE(rn.nspname||'.'||rt.relname,'') AS referenced_table FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid JOIN pg_namespace n ON n.oid=t.relnamespace LEFT JOIN pg_class rt ON rt.oid=c.confrelid LEFT JOIN pg_namespace rn ON rn.oid=rt.relnamespace WHERE n.nspname IN ('onmaru','onmaru_registry') ORDER BY n.nspname,t.relname,c.conname");
            queries.put("indexes", "SELECT schemaname,tablename,indexname,indexdef FROM pg_indexes WHERE schemaname IN ('onmaru','onmaru_registry') ORDER BY schemaname,tablename,indexname");
            queries.put("views", "SELECT schemaname,viewname,definition FROM pg_views WHERE schemaname IN ('onmaru','onmaru_registry') ORDER BY schemaname,viewname");
            queries.put("enums", "SELECT n.nspname AS schema_name,t.typname,e.enumlabel,e.enumsortorder FROM pg_type t JOIN pg_enum e ON e.enumtypid=t.oid JOIN pg_namespace n ON n.oid=t.typnamespace WHERE n.nspname IN ('onmaru','onmaru_registry') ORDER BY n.nspname,t.typname,e.enumsortorder");
            queries.put("extensions", "SELECT extname,extversion FROM pg_extension ORDER BY extname");
            for (var q : queries.entrySet()) {
                var rows = new ArrayList<Map<String,Object>>();
                try (var st=c.createStatement(); var rs=st.executeQuery(q.getValue())) {
                    var meta=rs.getMetaData();
                    while(rs.next()) { var row=new TreeMap<String,Object>();
                        for(int i=1;i<=meta.getColumnCount();i++) row.put(meta.getColumnLabel(i),rs.getObject(i));
                        rows.add(row);
                    }
                }
                snapshot.put(q.getKey(),rows);
            }
        }
        var out=Path.of(System.getenv("ONMARU_DB_DOCS_OUTPUT"));
        Files.createDirectories(out);
        Files.writeString(out.resolve("snapshot.json"),new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(snapshot)+"\n");
        // Replay the immediately previous version before upgrading to the same latest schema.
        var migrations=flyway.info().applied();
        if(migrations.length>1) {
            String previous=migrations[migrations.length-2].getVersion().toString();
            String database="upgrade_"+UUID.randomUUID().toString().replace("-", "");
            try(var c=DriverManager.getConnection(url,"onmaru_test","onmaru_test"); var st=c.createStatement()) { st.execute("CREATE DATABASE "+database); }
            String upgrade=url.substring(0,url.lastIndexOf('/')+1)+database;
            Flyway.configure().dataSource(upgrade,"onmaru_test","onmaru_test").locations("classpath:db/migration/baseline").target(previous).load().migrate();
            var latest=Flyway.configure().dataSource(upgrade,"onmaru_test","onmaru_test").locations("classpath:db/migration/baseline").load();
            latest.migrate(); latest.validate();
            var broken=Files.createTempDirectory("onmaru-invalid-migration");
            try {
                Files.writeString(broken.resolve("V999__invalid_upgrade.sql"), "THIS IS INVALID SQL;");
                var invalid=Flyway.configure().dataSource(upgrade,"onmaru_test","onmaru_test")
                        .locations("classpath:db/migration/baseline", "filesystem:"+broken).load();
                org.junit.jupiter.api.Assertions.assertThrows(org.flywaydb.core.api.FlywayException.class, invalid::migrate);
            } finally { Files.deleteIfExists(broken.resolve("V999__invalid_upgrade.sql")); Files.deleteIfExists(broken); }
        }
    }
}
