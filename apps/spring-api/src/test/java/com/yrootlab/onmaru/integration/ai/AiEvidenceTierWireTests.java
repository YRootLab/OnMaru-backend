package com.yrootlab.onmaru.integration.ai;

import com.fasterxml.jackson.databind.*;
import com.yrootlab.onmaru.integration.ai.plan.AiPlanWireCodec;
import com.yrootlab.onmaru.journey.worker.AiProposalException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class AiEvidenceTierWireTests {
    final ObjectMapper json=new ObjectMapper();final AiPlanWireCodec codec=new AiPlanWireCodec();
    private com.fasterxml.jackson.databind.node.ObjectNode packet() throws Exception {
        return (com.fasterxml.jackson.databind.node.ObjectNode)json.readTree("""
          {"schemaVersion":"ai-execute-result.v1","runId":"11111111-1111-4111-8111-111111111111","planHash":"sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
          "versions":{"corpusRevision":"rev-1","configHash":"hash","questionDictionaryVersion":"dict-1","sourceRevocationSequence":0},
          "proposal":{"places":[{"reasonClaims":[{"tier":"A"}]}],"summaryClaims":[]},"evidence":{"evidence":[{"tier":"A"}]},"resultReason":null}
          """);
    }
    @Test void optionalTierIsReadWithoutInventingCAndMalformedTierIsNotDiagnosticFailOpen() throws Exception {
        var root=packet();assertThat(codec.readResult(json.writeValueAsBytes(root)).evidence()).isNotNull();
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.at("/evidence/evidence/0")).remove("tier");
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.at("/proposal/places/0/reasonClaims/0")).remove("tier");
        assertThat(codec.readResult(json.writeValueAsBytes(root)).evidence().toString()).doesNotContain("tier");
        for(var value:new String[]{"D","UNKNOWN","a"}) {
            root=packet();((com.fasterxml.jackson.databind.node.ObjectNode)root.at("/evidence/evidence/0")).put("tier",value);
            byte[] bytes=json.writeValueAsBytes(root);assertThatThrownBy(()->codec.readResult(bytes)).isInstanceOf(AiProposalException.class);
        }
        root=packet();((com.fasterxml.jackson.databind.node.ObjectNode)root.at("/proposal/places/0/reasonClaims/0")).putNull("tier");
        byte[] bytes=json.writeValueAsBytes(root);assertThatThrownBy(()->codec.readResult(bytes)).isInstanceOf(AiProposalException.class);
    }
    @Test void acceptsNullableSupportTypeAndDistinguishesReportedEmptyConditions() throws Exception {
        var root=packet();
        var claim=(com.fasterxml.jackson.databind.node.ObjectNode)root.at("/proposal/places/0/reasonClaims/0");
        claim.put("supportType","CANONICAL_VALUE");
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.get("proposal")).put("unverifiedConditionsStatus","REPORTED");
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.get("proposal")).set("unverifiedConditions",json.createArrayNode());
        assertThat(codec.readResult(json.writeValueAsBytes(root)).proposal()).isNotNull();
        claim.put("supportType","NOT_A_SUPPORT_TYPE");
        assertThatThrownBy(() -> codec.readResult(json.writeValueAsBytes(root))).isInstanceOf(AiProposalException.class);
        claim.putNull("supportType");
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.get("proposal")).put("unverifiedConditionsStatus","NOT_REPORTED");
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.get("proposal")).set("unverifiedConditions",json.createArrayNode().add("hidden condition"));
        assertThatThrownBy(() -> codec.readResult(json.writeValueAsBytes(root))).isInstanceOf(AiProposalException.class);
    }
}
