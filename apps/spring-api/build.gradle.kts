plugins {
    id("onmaru.spring-boot-app-conventions")
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

springBoot {
    buildInfo {
        properties {
            excludes.set(setOf("time"))
            additional = mapOf(
                "gitSha" to providers.environmentVariable("ONMARU_BUILD_GIT_SHA").getOrElse("unknown")
            )
        }
    }
}

dependencyManagement {
    dependencies {
        dependency("com.fasterxml.jackson.core:jackson-core:2.21.7")
        dependency("com.fasterxml.jackson.core:jackson-databind:2.21.7")
        dependency("tools.jackson.core:jackson-core:3.1.7")
        dependency("tools.jackson.core:jackson-databind:3.1.7")
        dependency("org.apache.tomcat.embed:tomcat-embed-core:11.0.26")
        dependency("org.apache.tomcat.embed:tomcat-embed-el:11.0.26")
        dependency("org.apache.tomcat.embed:tomcat-embed-websocket:11.0.26")
    }
}

dependencies {
    implementation(project(":adapters:persistence-jdbc"))
    implementation(project(":adapters:tourism-api"))
    implementation(project(":adapters:persistence-jdbc"))
    implementation(project(":modules:audio"))
    implementation(project(":modules:catalog"))
    implementation(project(":modules:kcontents"))
    implementation(project(":modules:community"))
    implementation(project(":modules:identity"))
    implementation(project(":modules:insights"))
    implementation(project(":modules:journey"))
    implementation(project(":modules:operations"))
    implementation(project(":modules:shared-web"))
    implementation(project(":modules:stamp"))
    implementation(project(":modules:map-collab"))

    constraints {
        implementation("com.fasterxml.jackson.core:jackson-core:2.21.7")
        implementation("com.fasterxml.jackson.core:jackson-databind:2.21.7")
        implementation("tools.jackson.core:jackson-core:3.1.7")
        implementation("tools.jackson.core:jackson-databind:3.1.7")
        implementation("org.apache.tomcat.embed:tomcat-embed-core:11.0.26")
        implementation("org.apache.tomcat.embed:tomcat-embed-el:11.0.26")
        implementation("org.apache.tomcat.embed:tomcat-embed-websocket:11.0.26")
    }

    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    implementation("org.springframework.boot:spring-boot-flyway")
    implementation("org.springframework.security:spring-security-crypto")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.5")
    implementation("io.micrometer:micrometer-tracing-bridge-otel")
    runtimeOnly("io.micrometer:micrometer-registry-otlp")
    runtimeOnly("io.opentelemetry:opentelemetry-exporter-otlp")
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation(libs.archunit.junit5)
    testImplementation(libs.testcontainers)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly(libs.postgresql)
}

val requestedSpringApiShard = providers.gradleProperty("onmaru.test.shard")

tasks.named<Test>("test") {
    requestedSpringApiShard.orNull?.let { shard ->
        filter {
            when (shard) {
                "unit-contract" -> {
                    excludeTestsMatching("com.yrootlab.onmaru.testing.postgres.*")
                    excludeTestsMatching("com.yrootlab.onmaru.tourism.audio.*")
                }
                "postgres-catalog" -> includeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Catalog*")
                "postgres-audio" -> {
                    includeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Audio*")
                    includeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Odii*")
                    includeTestsMatching("com.yrootlab.onmaru.tourism.audio.*")
                }
                "postgres-other" -> {
                    includeTestsMatching("com.yrootlab.onmaru.testing.postgres.*")
                    excludeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Catalog*")
                    excludeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Audio*")
                    excludeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Odii*")
                }
                else -> error("Unknown onmaru.test.shard: $shard")
            }
        }
    }
}

// Strict, isolated migration/JDBC lane. Kept separate from the normal spring-api
// test task so ARM64 PostGIS emulation is observable without weakening CI gates.
tasks.register<Test>("jdbcAcceptanceTest") {
    description = "Runs strict Flyway/PostgreSQL migration and JDBC acceptance tests"
    group = "verification"
    testClassesDirs = tasks.named<Test>("test").get().testClassesDirs
    classpath = tasks.named<Test>("test").get().classpath
    include("**/DatabaseMigrationContractTests.class")
    // The 911 lane is intentionally a real PostgreSQL/Testcontainers acceptance
    // gate, not only a Flyway schema check. Keep the caller-owned transaction and
    // worker projection journeys in this isolated task as well.
    include("**/testing/transaction/*Tests.class")
    include("**/testing/postgres/JdbcExplorationStoreIntegrationTests.class")
    reports.junitXml.outputLocation.set(layout.buildDirectory.dir("test-results/jdbcAcceptanceTest"))
    reports.html.outputLocation.set(layout.buildDirectory.dir("reports/tests/jdbcAcceptanceTest"))
    shouldRunAfter(tasks.named("testClasses"))
}
