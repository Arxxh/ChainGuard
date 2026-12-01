package dev.chainguard.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.chainguard.exception.NotFoundException;
import dev.chainguard.model.TraceContext;
import dev.chainguard.model.TraceEvent;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class TraceRepository {
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public TraceRepository(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void save(TraceContext context) {
        jdbc.sql("INSERT INTO operations(id, kind, created_at) VALUES (?, ?, ?)")
                .params(context.id(), context.kind(), Timestamp.from(context.timestamp()))
                .update();
        for (TraceEvent event : context.events()) {
            jdbc.sql(
                            """
                    INSERT INTO crypto_traces(id, operation_id, sequence, block_index, algorithm,
                      operation_type, success, duration_nanos, created_at, details)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))
                    """)
                    .params(
                            event.id(),
                            event.operationId(),
                            event.sequence(),
                            event.blockIndex(),
                            event.algorithm(),
                            event.operationType(),
                            event.success(),
                            event.durationNanos(),
                            Timestamp.from(event.timestamp()),
                            json(event.details()))
                    .update();
        }
    }

    @Transactional(readOnly = true)
    public OperationTrace get(UUID id) {
        OperationTrace operation =
                jdbc.sql("SELECT id, kind, created_at FROM operations WHERE id = ?")
                        .param(id)
                        .query(this::mapOperationRow)
                        .optional()
                        .orElseThrow(() -> new NotFoundException("Operation not found"));
        List<TraceEvent> events =
                jdbc.sql("SELECT * FROM crypto_traces WHERE operation_id = ? ORDER BY sequence")
                        .param(id)
                        .query(this::mapTraceEventRow)
                        .list();
        return new OperationTrace(id, operation.kind(), operation.timestamp(), events);
    }

    private OperationTrace mapOperationRow(ResultSet row, int rowNumber) throws SQLException {
        return new OperationTrace(
                row.getObject("id", UUID.class),
                row.getString("kind"),
                row.getTimestamp("created_at").toInstant(),
                List.of());
    }

    private TraceEvent mapTraceEventRow(ResultSet row, int rowNumber) throws SQLException {
        return new TraceEvent(
                row.getObject("id", UUID.class),
                row.getObject("operation_id", UUID.class),
                row.getInt("sequence"),
                row.getObject("block_index", Long.class),
                row.getString("algorithm"),
                row.getString("operation_type"),
                row.getBoolean("success"),
                row.getLong("duration_nanos"),
                row.getTimestamp("created_at").toInstant(),
                details(row.getString("details")));
    }

    private String json(Map<String, String> details) {
        try {
            return mapper.writeValueAsString(details);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot encode safe trace details");
        }
    }

    private Map<String, String> details(String json) {
        try {
            return mapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Cannot decode trace details");
        }
    }

    public record OperationTrace(
            UUID operationId, String kind, Instant timestamp, List<TraceEvent> events) {}
}
