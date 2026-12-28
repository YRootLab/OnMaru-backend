package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.JsonNode;
import com.yrootlab.onmaru.config.secrets.SecretProvider;
import com.yrootlab.onmaru.integration.ai.security.InternalAiOperationHeadersFactory;
import com.yrootlab.onmaru.integration.ai.security.InternalAiOperationHeadersFactory.Operation;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.CallContext;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import static com.yrootlab.onmaru.web.planner.PlanDb.*;

@Component
final class PlannerAi {
    private final InternalAiOperationHeadersFactory signer;
    private final URI base;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    final boolean enabled;

    PlannerAi(SecretProvider secrets, @Value("${onmaru.ai.base-url:http://localhost:8000}") String url,
              @Value("${onmaru.planner.ai-enabled:false}") boolean enabled){
        this.enabled=enabled;
        this.base=URI.create(url);
        this.signer=new InternalAiOperationHeadersFactory(secrets,Clock.systemUTC());
    }

    HttpRequest request(Operation op, UUID key,JsonNode body){
        check(enabled,503,"AI_DISABLED");
        int seconds=op==Operation.CHAT?25:210;
        var context=new CallContext(key.toString(),key,UUID.randomUUID().toString().replace("-",""),Instant.now().plusSeconds(seconds));
        var builder=HttpRequest.newBuilder(base.resolve(op==Operation.CHAT?"/internal/planner/chat":"/internal/planner/diary"))
            .version(HttpClient.Version.HTTP_1_1).header("Content-Type","application/json").header("Idempotency-Key",key.toString()).timeout(Duration.ofSeconds(seconds));
        signer.headers(op,context,"planner-v1").forEach(builder::header);
        return builder.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
    }

    JsonNode chat(UUID op,JsonNode body){
        try{
            var response=client.send(request(Operation.CHAT,op,body),HttpResponse.BodyHandlers.ofString());
            check(response.statusCode()==200,503,"AI_UNAVAILABLE");
            var result=JSON.readTree(response.body());
            check(result!=null&&result.path("answer").isTextual()&&!result.path("answer").asText().isBlank()
                &&result.path("answer").asText().length()<=800&&result.path("indices").isArray()
                &&result.path("indices").size()<=3&&!result.path("indices").isEmpty(),502,"INVALID_PROPOSAL");
            return result;
        }catch(InterruptedException ex){Thread.currentThread().interrupt();throw new Failure(503,"AI_UNAVAILABLE");}
        catch(java.io.IOException ex){throw new Failure(503,"AI_UNAVAILABLE");}
    }
}
