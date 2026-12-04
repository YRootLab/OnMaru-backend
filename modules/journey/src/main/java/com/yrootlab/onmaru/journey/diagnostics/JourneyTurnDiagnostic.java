package com.yrootlab.onmaru.journey.diagnostics;
import java.util.*;
public record JourneyTurnDiagnostic(UUID turnId,UUID runId,String maskedQuery,Map<String,Object> stepSummary,
        String failureCode,Map<String,Object> stageLatenciesMs,Map<String,Object> versions,String status) { }
