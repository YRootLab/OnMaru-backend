package com.yrootlab.onmaru.journey.diagnostics;
import java.util.*;
/** Internal query boundary. An admin HTTP projection and its authorization are owned by #893. */
public interface JourneyDiagnosticQueryPort { List<JourneyTurnDiagnostic> findByRunId(UUID runId); }
