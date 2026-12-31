package com.yrootlab.onmaru.web.locale;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.config.secrets.SecretProvider;
import com.yrootlab.onmaru.integration.ai.AiIntegrationProperties;
import com.yrootlab.onmaru.integration.ai.security.InternalAiOperationHeadersFactory;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.CallContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import javax.sql.DataSource;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/** Translates public catalog fields only. Identity, provenance and source audio remain unchanged. */
@Component
public final class PublicContentLocalizer {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(PublicContentLocalizer.class);
    private static final Pattern KOREAN = Pattern.compile("[가-힣]");
    private final Map<String,String> memory = new ConcurrentHashMap<>();
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<String> pending=ConcurrentHashMap.newKeySet();
    private final Semaphore queued=new Semaphore(12);

    @jakarta.annotation.PreDestroy
    void stop() { workers.shutdownNow(); }

    private final Semaphore admission = new Semaphore(4);
    private final ObjectProvider<DataSource> sources;
    private final AiIntegrationProperties properties;
    private final InternalAiOperationHeadersFactory headers;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(3)).build();

    public PublicContentLocalizer(ObjectProvider<DataSource> sources, AiIntegrationProperties properties,
            SecretProvider secrets, ObjectProvider<ObjectMapper> mapper, Clock clock) {
        this.sources=sources; this.properties=properties; this.clock=clock;
        this.mapper=mapper.getIfAvailable(ObjectMapper::new);
        this.headers=new InternalAiOperationHeadersFactory(secrets,clock);
    }

    static String fingerprint(String text) { return fingerprint(text,"en"); }

    static String fingerprint(String text, String locale) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(("public-"+locale+"-v1:"+text).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    public Map<String,String> translate(Collection<String> texts) {
        return translate(texts,"en",false);
    }

    Map<String,String> translateInteractive(Collection<String> texts) {
        return translate(texts,"en",true);
    }

    Map<String,String> translate(Collection<String> texts, String locale, boolean interactive) {
        if (!Set.of("en","ja","zh").contains(locale)) return Map.of();
        var original = new LinkedHashMap<String,String>();
        for (String text : texts) if (text != null && text.length() <= 3000 && KOREAN.matcher(text).find())
            original.putIfAbsent(fingerprint(text,locale),text);
        if (original.isEmpty()) return Map.of();
        var values = new ConcurrentHashMap<String,String>();
        original.keySet().forEach(key -> { if(memory.containsKey(key)) values.put(key,memory.get(key)); });
        readCache(original.keySet(),values,locale);
        var chunks = new ArrayList<Map<String,String>>();
        var chunk = new LinkedHashMap<String,String>();
        int chars=0;
        for (var entry : original.entrySet()) {
            if(values.containsKey(entry.getKey())) continue;
            if(chunk.size()>=48 || chars+entry.getValue().length()>24000) {
                chunks.add(chunk); chunk=new LinkedHashMap<>(); chars=0;
            }
            chunk.put(entry.getKey(),entry.getValue()); chars+=entry.getValue().length();
        }
        if(!chunk.isEmpty()) chunks.add(chunk);
        // Request threads return only committed cache hits. Reserve capacity before scheduling.
        for(var batch : chunks) {
            if(!queued.tryAcquire()) break;
            batch.keySet().removeIf(key -> !pending.add(key));
            if(batch.isEmpty()) { queued.release(); continue; }
            try {
                workers.execute(() -> {
                    try { fetch(batch,locale); }
                    finally { pending.removeAll(batch.keySet()); queued.release(); }
                });
            } catch (RejectedExecutionException stopping) {
                pending.removeAll(batch.keySet());
                queued.release();
                break;
            }
        }
        var result = new HashMap<String,String>();
        values.forEach((key,value) -> { if(original.containsKey(key)) result.put(original.get(key),value); });
        return result;
    }

    private Map<String,String> fetch(Map<String,String> texts, String locale) {
        boolean acquired=false;
        try {
            acquired=admission.tryAcquire(3,TimeUnit.SECONDS);
            if(!acquired) return Map.of();
            var cached = new HashMap<String,String>();
            texts.keySet().forEach(key -> { if(memory.containsKey(key)) cached.put(key,memory.get(key)); });
            if(cached.size()==texts.size()) return cached;
            var context=new CallContext(UUID.randomUUID().toString(),UUID.randomUUID(),
                    UUID.randomUUID().toString().replace("-",""),clock.instant().plusSeconds(25));
            var request=HttpRequest.newBuilder(properties.baseUrl().resolve("/internal/v1/content/localize"))
                    .timeout(Duration.ofSeconds(24)).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(Map.of("locale",locale,"texts",texts))));
            headers.headers(InternalAiOperationHeadersFactory.Operation.LOCALIZE,context,"public-content").forEach(request::header);
            var response=http.send(request.build(),HttpResponse.BodyHandlers.ofByteArray());
            if(response.statusCode()!=200 || response.body().length>524288) {
                log.warn("public content localization unavailable status={}",response.statusCode());
                return Map.of();
            }
            var translated=mapper.readTree(response.body()).path("texts");
            var accepted=new HashMap<String,String>();
            texts.forEach((key,original) -> {
                var item=translated.path(key);
                if(item.isTextual() && !item.asText().isBlank() && item.asText().length()<=6000
                        && !KOREAN.matcher(item.asText()).find()) accepted.put(key,item.asText());
            });
            if(memory.size()>10000) memory.clear();
            memory.putAll(accepted);
            writeCache(accepted,locale);
            return accepted;
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); return Map.of(); }
        catch (Exception error) {
            log.warn("public content localization unavailable type={}",error.getClass().getSimpleName());
            return Map.of();
        }
        finally { if(acquired) admission.release(); }
    }

    private void readCache(Set<String> keys,Map<String,String> values, String locale) {
        var dataSource=sources.getIfAvailable();
        if(dataSource==null) return;
        var missing=keys.stream().filter(key -> !values.containsKey(key)).toList();
        if(missing.isEmpty()) return;
        String placeholders=String.join(",",Collections.nCopies(missing.size(),"?"));
        try(var connection=dataSource.getConnection();
            var statement=connection.prepareStatement(
                "SELECT source_hash,translated_text FROM onmaru.public_content_translations WHERE locale=? AND source_hash IN ("+placeholders+")")) {
            statement.setString(1,locale);
            for(int i=0;i<missing.size();i++) statement.setString(i+2,missing.get(i));
            try(var rows=statement.executeQuery()) {
                if(memory.size()>10000) memory.clear();
                while(rows.next()) { var key=rows.getString(1); var text=rows.getString(2); values.put(key,text); memory.put(key,text); }
            }
        } catch(Exception ignored) { /* Durable cache is optional for core catalog availability. */ }
    }

    private void writeCache(Map<String,String> values, String locale) {
        var dataSource=sources.getIfAvailable();
        if(dataSource==null || values.isEmpty()) return;
        try(var connection=dataSource.getConnection();
            var statement=connection.prepareStatement(
                "INSERT INTO onmaru.public_content_translations(source_hash,locale,translated_text) VALUES (?,?,?) ON CONFLICT DO NOTHING")) {
            for(var item : values.entrySet()) {
                statement.setString(1,item.getKey()); statement.setString(2,locale); statement.setString(3,item.getValue()); statement.addBatch();
            }
            statement.executeBatch();
        } catch(Exception ignored) { /* Memory cache still serves verified translations. */ }
    }
}

