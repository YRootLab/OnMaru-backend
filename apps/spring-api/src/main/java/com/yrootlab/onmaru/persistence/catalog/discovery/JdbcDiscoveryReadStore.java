package com.yrootlab.onmaru.persistence.catalog.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.catalog.application.discoveryquery.DiscoveryQuery;
import com.yrootlab.onmaru.catalog.application.discoveryquery.DiscoveryQuery.Place;
import com.yrootlab.onmaru.catalog.application.discoveryquery.DiscoveryQuery.Relation;
import com.yrootlab.onmaru.catalog.application.discoveryquery.DiscoveryQuery.Snapshot;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Reads the current visible view, or a retained revision under precisely the same approval gate. */
public final class JdbcDiscoveryReadStore {
    private static final String ACTIVE = """
            SELECT p.revision_id,p.content_id,p.place_id,p.role,p.region_code,p.raw,
                   labels.label->'placeSummaryPoints' AS place_summary_points,
                   COALESCE(ids.public_id, 'p-tourapi-' || trim(both '-' from regexp_replace(lower(p.content_id),'[^a-z0-9]+','-','g'))) AS public_id,
                   region.name AS region_name,
                   EXISTS (SELECT 1 FROM onmaru.catalog_active_datasets a JOIN onmaru.catalog_place_versions v
                           ON v.revision_id=a.revision_id AND v.place_id=p.place_id AND v.status='ACTIVE'
                           JOIN onmaru.catalog_dataset_revisions rev ON rev.id=a.revision_id AND rev.status='PUBLISHED'
                           WHERE a.dataset='kto-korean-tour' AND ids.public_id IS NOT NULL) AS save_available,
                   EXISTS (SELECT 1 FROM onmaru.journey_saved_places s WHERE s.member_id=? AND s.place_id=ids.public_id) AS saved,
                   (SELECT count(DISTINCT story.id) FROM onmaru.audio_place_odii_links link
                    JOIN onmaru.audio_odii_stories story ON story.spot_id=link.spot_id
                    JOIN onmaru.catalog_active_datasets audio_active ON audio_active.dataset='odii-audio'
                    JOIN onmaru.audio_story_versions story_version ON story_version.revision_id=audio_active.revision_id
                       AND story_version.story_id=story.id AND story_version.status='ACTIVE'
                    WHERE link.place_id=p.place_id AND link.review_status='APPROVED') AS story_count
            FROM onmaru.selected_discovery_public_visible p
            LEFT JOIN onmaru.k_content_active_candidate_labels labels ON labels.content_id=p.content_id
            LEFT JOIN onmaru.catalog_place_public_ids ids ON ids.place_id=p.place_id
            LEFT JOIN onmaru.map_region_display_names region ON region.provider_code=p.region_code
            ORDER BY p.place_id
            """;
    private static final String RETAINED_VISIBILITY = """
            WITH visible AS (
                SELECT p.revision_id,p.content_id,p.place_id,p.role,p.region_code,p.raw
                FROM onmaru.selected_discovery_public_items p
                JOIN onmaru.selected_discovery_candidates c ON c.revision_id=p.revision_id AND c.content_id=p.content_id
                JOIN onmaru.selected_discovery_approvals approval ON approval.content_id=p.content_id
                JOIN onmaru.selected_discovery_revisions revision ON revision.id=p.revision_id AND revision.status='PUBLISHED'
                WHERE p.revision_id=? AND c.decision='INCLUDE' AND c.diff_status<>'MISSING'
                  AND c.list_hash=approval.list_hash AND c.detail_hash=approval.detail_hash
                  AND p.role=approval.role AND approval.detail_reviewed AND approval.rights_reviewed
                  AND btrim(approval.evidence_ref)<>''
            )
            """;
    private static final String RETAINED = RETAINED_VISIBILITY + """
            SELECT p.revision_id,p.content_id,p.place_id,p.role,p.region_code,p.raw,
                   labels.label->'placeSummaryPoints' AS place_summary_points,
                   COALESCE(ids.public_id, 'p-tourapi-' || trim(both '-' from regexp_replace(lower(p.content_id),'[^a-z0-9]+','-','g'))) AS public_id,
                   region.name AS region_name,
                   EXISTS (SELECT 1 FROM onmaru.catalog_active_datasets a JOIN onmaru.catalog_place_versions v
                           ON v.revision_id=a.revision_id AND v.place_id=p.place_id AND v.status='ACTIVE'
                           JOIN onmaru.catalog_dataset_revisions rev ON rev.id=a.revision_id AND rev.status='PUBLISHED'
                           WHERE a.dataset='kto-korean-tour' AND ids.public_id IS NOT NULL) AS save_available,
                   EXISTS (SELECT 1 FROM onmaru.journey_saved_places s WHERE s.member_id=? AND s.place_id=ids.public_id) AS saved,
                   (SELECT count(DISTINCT story.id) FROM onmaru.audio_place_odii_links link
                    JOIN onmaru.audio_odii_stories story ON story.spot_id=link.spot_id
                    JOIN onmaru.catalog_active_datasets audio_active ON audio_active.dataset='odii-audio'
                    JOIN onmaru.audio_story_versions story_version ON story_version.revision_id=audio_active.revision_id
                       AND story_version.story_id=story.id AND story_version.status='ACTIVE'
                    WHERE link.place_id=p.place_id AND link.review_status='APPROVED') AS story_count
            FROM visible p
            LEFT JOIN onmaru.k_content_active_candidate_labels labels ON labels.content_id=p.content_id
            LEFT JOIN onmaru.catalog_place_public_ids ids ON ids.place_id=p.place_id
            LEFT JOIN onmaru.map_region_display_names region ON region.provider_code=p.region_code
            ORDER BY p.place_id
            """;
    private static final String RELATION_FIELDS = """
            SELECT r.id,r.place_id,r.k_content_id,w.title,w.work_type,r.relation_type,
                   COALESCE((SELECT array_agg(DISTINCT tag.code) FROM onmaru.k_content_work_tags wt
                     JOIN onmaru.k_content_tags tag ON tag.id=wt.tag_id AND tag.active
                     JOIN onmaru.k_content_metadata_sources src ON src.id=wt.source_id AND src.status='VERIFIED'
                     WHERE wt.k_content_id=w.id AND wt.status='VERIFIED'), ARRAY[]::varchar[]) AS work_tags,
                   COALESCE((SELECT array_agg(DISTINCT tag.code) FROM onmaru.k_content_relation_tags rt
                     JOIN onmaru.k_content_tags tag ON tag.id=rt.tag_id AND tag.active
                     JOIN onmaru.k_content_relation_evidence evidence ON evidence.id=rt.evidence_id AND evidence.status='VERIFIED'
                     WHERE rt.relation_id=r.id AND rt.status='VERIFIED'), ARRAY[]::varchar[]) AS relation_tags,
                   COALESCE((SELECT array_agg(DISTINCT party.id::text) FROM onmaru.k_content_credits credit
                     JOIN onmaru.k_content_creative_parties party ON party.id=credit.party_id AND party.status IN ('AUTO_VERIFIED','HUMAN_VERIFIED')
                     JOIN onmaru.k_content_metadata_sources src ON src.id=credit.source_id AND src.status='VERIFIED'
                     WHERE credit.k_content_id=w.id AND credit.role IN ('ARTIST','GROUP')), ARRAY[]::text[]) AS artist_ids
            FROM onmaru.k_content_public_relations r
            JOIN onmaru.k_contents w ON w.id=r.k_content_id
            """;
    private static final String RELATIONS = RELATION_FIELDS + """
            WHERE r.place_id = ANY(?)
            ORDER BY r.place_id,r.verified_at DESC NULLS LAST,r.id
            """;

    private final DataSource dataSource;
    private final ObjectMapper mapper;
    public JdbcDiscoveryReadStore(DataSource dataSource, ObjectMapper mapper) {
        this.dataSource=dataSource; this.mapper=mapper;
    }
    public record Page(Snapshot snapshot, int total, Map<String,Object> facets, boolean more, String lastKey) {}

    private static final String PUBLIC_ID = "COALESCE(ids.public_id, 'p-tourapi-' || trim(both '-' from regexp_replace(lower(p.content_id),'[^a-z0-9]+','-','g')))";
    private static final String TOPICS = """
            ARRAY_REMOVE(ARRAY[
              CASE WHEN role='CORE_TRADITIONAL_PLACE' THEN 'TRADITIONAL_SPACE_HERITAGE' END,
              CASE WHEN role='TRADITIONAL_EXPERIENCE' THEN 'TRADITIONAL_EXPERIENCE' END,
              CASE WHEN role='SURROUNDING_CULTURE' AND food THEN 'TRADITIONAL_FOOD_TEA' END,
              CASE WHEN 'DRAMA'=ANY(types) THEN 'K_DRAMA' END,
              CASE WHEN 'MOVIE'=ANY(types) THEN 'K_MOVIE' END,
              CASE WHEN 'MUSIC_VIDEO'=ANY(types) THEN 'K_POP_MV' END],NULL)
            """;

    // Topics use only verified work types. No user, raw payload, audio or tag lookup.
    private static final String COUNTS = """
            WITH kinds AS (
              SELECT r.place_id,array_agg(DISTINCT w.work_type::text) types
              FROM onmaru.k_content_public_relations r JOIN onmaru.k_contents w ON w.id=r.k_content_id
              GROUP BY r.place_id
            ), base AS (
              SELECT p.role, p.raw->'fields'->>'lclsSystm3' LIKE 'FD%' food, types
              FROM onmaru.selected_discovery_public_visible p LEFT JOIN kinds USING(place_id)
            ) SELECT code,count(*) FROM base CROSS JOIN LATERAL unnest(
            """ + TOPICS + ") AS codes(code) GROUP BY code";

    // Each facet ignores only its own constraint. Work, artist and tags must match one relation.
    private static final String WINDOW = """
            , base AS (
              SELECT p.place_id,p.role,p.region_code,p.raw->'fields'->>'lclsSystm3' LIKE 'FD%%' food,
                CASE WHEN f->>'sort'='NAME' THEN '' WHEN p.role='CORE_TRADITIONAL_PLACE' THEN '0|'
                  WHEN p.role='TRADITIONAL_EXPERIENCE' THEN '1|' ELSE '2|' END
                || lower(coalesce(p.raw->'fields'->>'title','')) || '|' || %s AS sk
              FROM visible p LEFT JOIN onmaru.catalog_place_public_ids ids ON ids.place_id=p.place_id
              CROSS JOIN args
              WHERE f->>'odiiLinked' IS NULL OR (f->>'odiiLinked')::boolean=EXISTS (
                SELECT 1 FROM onmaru.audio_place_odii_links l
                JOIN onmaru.audio_odii_stories s ON s.spot_id=l.spot_id
                JOIN onmaru.catalog_active_datasets a ON a.dataset='odii-audio'
                JOIN onmaru.audio_story_versions v ON v.revision_id=a.revision_id AND v.story_id=s.id AND v.status='ACTIVE'
                WHERE l.place_id=p.place_id AND l.review_status='APPROVED')
            ), rel AS MATERIALIZED (
              %s
            ), tagged AS (
              SELECT b.*, %s AS topics FROM base b LEFT JOIN (
                SELECT place_id,array_agg(DISTINCT work_type::text) types FROM rel GROUP BY place_id
              ) kinds USING(place_id)
            ), matches AS MATERIALIZED (
              SELECT p.*,d,r.work_type,r.work_tags,r.relation_tags
              FROM tagged p LEFT JOIN rel r USING(place_id)
              CROSS JOIN args CROSS JOIN unnest(ARRAY['page','topic','regionCode','placeRole','type','workTagCode','relationTagCode']) dim(d)
              WHERE (d='topic' OR f->>'topic' IS NULL OR f->>'topic'=ANY(topics))
                AND (d='regionCode' OR f->>'regionCode' IS NULL OR region_code=f->>'regionCode')
                AND (d='placeRole' OR f->>'placeRole' IS NULL OR role=f->>'placeRole')
                AND (NOT has_filter AND d NOT IN ('type','workTagCode','relationTagCode') OR
                  (r.id IS NOT NULL AND (d='topic' OR CASE f->>'topic' WHEN 'K_DRAMA' THEN work_type='DRAMA'
                    WHEN 'K_MOVIE' THEN work_type='MOVIE' WHEN 'K_POP_MV' THEN work_type='MUSIC_VIDEO' ELSE true END)
                    AND (f->>'workId' IS NULL OR r.k_content_id::text=f->>'workId')
                    AND (d='type' OR f->>'type' IS NULL OR r.work_type=f->>'type')
                    AND (f->>'artistId' IS NULL OR f->>'artistId'=ANY(r.artist_ids))
                    AND (d='workTagCode' OR cardinality(wt)=0 OR wt && r.work_tags::text[])
                    AND (d='relationTagCode' OR cardinality(rt)=0 OR rt && r.relation_tags::text[])))
            ), selected AS (
              SELECT DISTINCT place_id,sk COLLATE "C" AS k FROM matches WHERE d='page'
            ), windowed AS (
              SELECT * FROM selected WHERE k > coalesce(?::text,'') ORDER BY k LIMIT ?
            )
            SELECT 'page',place_id::text,k COLLATE "C",0 FROM windowed
            UNION ALL SELECT 'total',NULL,NULL,count(*) FROM selected
            UNION ALL SELECT d,code,max(region.name),count(DISTINCT place_id)
              FROM matches CROSS JOIN LATERAL unnest(CASE d
                WHEN 'topic' THEN topics WHEN 'regionCode' THEN ARRAY[region_code::text]
                WHEN 'placeRole' THEN ARRAY[role::text] WHEN 'type' THEN ARRAY[work_type::text]
                WHEN 'workTagCode' THEN work_tags::text[] WHEN 'relationTagCode' THEN relation_tags::text[] END) codes(code)
              LEFT JOIN onmaru.map_region_display_names region ON d='regionCode' AND region.provider_code=code
              WHERE code IS NOT NULL GROUP BY d,code
            ORDER BY 1,3,2
            """.formatted(PUBLIC_ID,
                    RELATION_FIELDS+"WHERE r.place_id IN (SELECT place_id FROM base)", TOPICS);

    private static final String ARGS = """
            , args AS (SELECT ?::jsonb f, ?::text[] wt, ?::text[] rt, ?::boolean has_filter)
            """;

    public Page page(UUID revision, UUID member, DiscoveryQuery.Filters filters, String after) {
        return query(revision,member,filters,after,null,false);
    }

    public Snapshot detail(String id,UUID member) {
        var page=query(null,member,null,null,id,false);
        return page==null?null:page.snapshot();
    }

    public Page topics() {
        return query(null,null,null,null,null,true);
    }

    private Page query(UUID requestedRevision, UUID memberId, DiscoveryQuery.Filters filters,
                       String after, String detail, boolean topicsOnly) {
        try (var connection=dataSource.getConnection()) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            try {
                UUID active, revision;
                Instant publishedAt;
                // Pin the revision and transaction-local settings in one round trip.
                try(var meta=connection.prepareStatement("""
                        SELECT a.revision_id,r.id,r.published_at,
                               set_config('jit','off',true),set_config('statement_timeout','5s',true)
                        FROM onmaru.selected_discovery_active a
                        JOIN onmaru.selected_discovery_revisions r ON r.id=coalesce(?::uuid,a.revision_id)
                        WHERE a.singleton AND r.status='PUBLISHED' AND r.published_at IS NOT NULL
                        """)) {
                    meta.setQueryTimeout(5);
                    meta.setObject(1,requestedRevision);
                    try(var row=meta.executeQuery()) {
                        if(!row.next()) { connection.rollback(); return null; }
                        active=row.getObject(1,UUID.class);
                        revision=row.getObject(2,UUID.class);
                        publishedAt=row.getTimestamp(3).toInstant();
                    }
                }
                var empty=new Snapshot(revision,publishedAt,List.of());
                var facets=new java.util.LinkedHashMap<String,Object>();
                if(topicsOnly) {
                    try(var stmt=connection.prepareStatement(COUNTS);var rows=stmt.executeQuery()) {
                        while(rows.next()) facets.put(rows.getString(1), rows.getLong(2));
                    }
                    connection.commit();
                    return new Page(empty,0,facets,false,null);
                }
                var ids=new ArrayList<UUID>();
                int total=0;
                boolean more=false;
                String last=null;
                boolean retained=!active.equals(revision);
                if(filters!=null) {
                    String visible=retained?RETAINED_VISIBILITY
                            :"WITH visible AS (SELECT * FROM onmaru.selected_discovery_public_visible)";
                    var groups=new java.util.LinkedHashMap<String,java.util.TreeMap<String,Map<String,Object>>>();
                    for(var key:List.of("topic","regionCode","placeRole","type","workTagCode","relationTagCode"))
                        groups.put(key,new java.util.TreeMap<>());
                    try(var stmt=connection.prepareStatement(visible+ARGS+WINDOW)) {
                        int i=1;
                        if(retained) stmt.setObject(i++,revision);
                        try { stmt.setString(i++,mapper.writeValueAsString(filters)); }
                        catch(java.io.IOException ex) { throw new IllegalStateException(ex); }
                        stmt.setArray(i++,connection.createArrayOf("text",filters.workTagCodes().toArray()));
                        stmt.setArray(i++,connection.createArrayOf("text",filters.relationTagCodes().toArray()));
                        stmt.setBoolean(i++,filters.workId()!=null || filters.type()!=null || filters.artistId()!=null
                                || !filters.workTagCodes().isEmpty() || !filters.relationTagCodes().isEmpty());
                        stmt.setString(i++,after);
                        stmt.setInt(i,filters.limit()+1);
                        try(var rows=stmt.executeQuery()) {
                            while(rows.next()) {
                                String d=rows.getString(1), code=rows.getString(2);
                                if("total".equals(d)) total=rows.getInt(4);
                                else if("page".equals(d)) {
                                    if(ids.size()==filters.limit()) more=true;
                                    else { ids.add(UUID.fromString(code)); last=rows.getString(3); }
                                } else {
                                    var entry=new java.util.LinkedHashMap<String,Object>();
                                    entry.put("code",code);
                                    if("regionCode".equals(d)) entry.put("labelKo",java.util.Objects.requireNonNullElse(rows.getString(3),code));
                                    if("placeRole".equals(d)) entry.put("labelKo",DiscoveryQuery.ROLE_KO.getOrDefault(code,code));
                                    entry.put("count",rows.getLong(4));
                                    groups.get(d).put(code,entry);
                                }
                            }
                        }
                    }
                    groups.forEach((d,entries)->facets.put(d,List.copyOf(entries.values())));
                    if(ids.isEmpty()) {
                        connection.commit();
                        return new Page(empty,total,facets,false,null);
                    }
                }
                var builders=new ArrayList<Builder>();
                String restriction=detail!=null?"WHERE "+PUBLIC_ID+" = ?":
                        "WHERE p.place_id = ANY(?)";
                String sql=(retained?RETAINED:ACTIVE).replace("ORDER BY p.place_id",restriction+" ORDER BY p.place_id");
                try (var statement=connection.prepareStatement(sql)) {
                    int position=1;
                    if(retained) statement.setObject(position++,revision);
                    statement.setObject(position++,memberId);
                    if(detail!=null) statement.setString(position,detail);
                    if(filters!=null) statement.setArray(position,connection.createArrayOf("uuid",ids.toArray()));
                    try (var result=statement.executeQuery()) {
                        while(result.next()) builders.add(read(result));
                    }
                }
                var byId=new HashMap<UUID,Builder>();
                for (var builder:builders) byId.put(builder.internalId,builder);
                if (!builders.isEmpty()) readRelations(connection,byId);
                connection.commit();
                var places=filters==null?builders.stream().map(Builder::build).toList():
                        ids.stream().map(byId::get).map(Builder::build).toList();
                return new Page(new Snapshot(revision,publishedAt,places),total,facets,more,last);
            } catch (Exception failure) { connection.rollback(); throw failure; }
        } catch (SQLException failure) { throw new IllegalStateException("Discovery read failed",failure); }
    }
    private Builder read(ResultSet row) throws SQLException {
        try {
            JsonNode fields=mapper.readTree(row.getString("raw")).path("fields");
            var b=new Builder();
            b.internalId=row.getObject("place_id",UUID.class); b.id=row.getString("public_id");
            b.name=value(fields,"title"); b.regionCode=row.getString("region_code"); b.regionName=row.getString("region_name");
            b.role=row.getString("role"); b.address=value(fields,"addr1");
            b.latitude=number(fields,"mapy"); b.longitude=number(fields,"mapx");
            b.description=value(fields,"overview"); b.lcls2=value(fields,"lclsSystm2"); b.lcls3=value(fields,"lclsSystm3");
            var summaries=row.getString("place_summary_points");
            if(summaries!=null) {
                var parsed=mapper.readTree(summaries);
                if(parsed.isArray()) for(var point:parsed) if(point.isTextual()) b.placeSummaryPoints.add(point.asText());
            }
            b.taxonomyLabel=value(fields,"lclsSystm3Name");
            b.imageUrl=value(fields,"firstimage");
            b.storyCount=row.getInt("story_count"); b.saveAvailable=row.getBoolean("save_available"); b.saved=row.getBoolean("saved");
            return b;
        } catch (java.io.IOException failure) { throw new IllegalStateException("Invalid approved source record",failure); }
    }
    private void readRelations(Connection connection,Map<UUID,Builder> builders) throws SQLException {
        try(var statement=connection.prepareStatement(RELATIONS)) {
            var ids=connection.createArrayOf("uuid",builders.keySet().toArray());
            statement.setArray(1,ids);
            try(var result=statement.executeQuery()) {
                while(result.next()) {
                    var place=builders.get(result.getObject("place_id",UUID.class));
                    if(place!=null) place.relations.add(new Relation(result.getString("id"),result.getString("k_content_id"),
                            result.getString("title"),result.getString("work_type"),result.getString("relation_type"),
                            strings(result.getArray("work_tags")),strings(result.getArray("relation_tags")),strings(result.getArray("artist_ids"))));
                }
            }
        }
    }
    private static Set<String> strings(java.sql.Array array) throws SQLException {
        var result=new HashSet<String>();
        if(array!=null) for(var item:(Object[])array.getArray()) if(item!=null) result.add(item.toString());
        return result;
    }
    private static String value(JsonNode fields,String key) {var node=fields.path(key);return node.isMissingNode()||node.isNull()||node.asText().isBlank()?null:node.asText();}
    private static Double number(JsonNode fields,String key) {try {var value=value(fields,key);return value==null?null:Double.valueOf(value);}catch(NumberFormatException ignored){return null;}}
    private static final class Builder {
        UUID internalId; String id,name,regionCode,regionName,role,address,description,lcls2,lcls3,taxonomyLabel,imageUrl;
        Double latitude,longitude; int storyCount; boolean saveAvailable,saved;
        List<Relation> relations=new ArrayList<>(); List<String> placeSummaryPoints=new ArrayList<>();
        Place build(){return new Place(id,internalId,name,regionCode,regionName,role,address,latitude,longitude,description,
                List.copyOf(placeSummaryPoints),imageUrl,lcls2,lcls3,taxonomyLabel,storyCount>0,storyCount,saveAvailable,saved,List.copyOf(relations));}
    }
}
