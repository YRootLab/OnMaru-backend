package com.yrootlab.onmaru.operations.diagnostics;

import java.time.Instant;
import java.util.*;

public interface DiagnosticOperationsPort {
    List<Failure> failures(Instant from,Instant to,String code,int limit,Position before);
    Optional<Candidate> candidate(UUID turnId);
    DiagnosticMetrics metrics(Instant from,Instant to);
    record Position(Instant receivedAt,UUID turnId) { }
    record Failure(UUID turnId,UUID runId,Instant receivedAt,String status,String failureCode,
            String maskedQuery,Map<String,Object> stageSummary) { }
    record Candidate(String maskedQuery,String failureCode) { }
}
