package com.yrootlab.onmaru.observability.planner;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import javax.sql.DataSource;
import java.sql.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class PlannerOperationsTests {
    @Test
    @SuppressWarnings("unchecked")
    void distinguishesLagFromMissingTelemetryAndRecovers() throws Exception {
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        var source = mock(DataSource.class);
        var connection = mock(Connection.class);
        var statement = mock(PreparedStatement.class);
        var rows = mock(ResultSet.class);
        when(provider.getIfAvailable()).thenReturn(source);
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(rows, rows, rows)
                .thenThrow(new SQLException()).thenReturn(rows);
        when(rows.next()).thenReturn(true);
        when(rows.getLong(1)).thenReturn(0L, 2L, 3L, 0L);
        when(rows.getDouble(2)).thenReturn(0d, 5d, 30d, 0d);
        var meters = new SimpleMeterRegistry();
        var ops = new PlannerOperations(provider, meters);
        ops.attach(() -> 4, () -> 2, true);
        ops.subscribed(true);
        for (String state : new String[]{"OK","WARNING","CRITICAL","UNKNOWN","OK"}) {
            ops.sample();
            assertEquals(state, ops.status().state());
            if (state.equals("UNKNOWN")) {
                assertNull(ops.status().pending());
                assertTrue(Double.isNaN(meters.get("onmaru.planner.outbox.pending").gauge().value()));
            }
        }
        ops.record(PlannerOperations.Event.CONFLICT);
        assertEquals("OK", ops.status().state());
        ops.subscribed(false);
        assertEquals("WARNING", ops.status().state());
        ops.subscribed(true);
        ops.record(PlannerOperations.Event.SERVER_ERROR);
        assertEquals(1L, ops.status().sinceStart().get(PlannerOperations.Event.SERVER_ERROR));
        assertEquals("WARNING", ops.status().state());
    }
}
