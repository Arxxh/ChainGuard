package dev.chainguard.model;

import java.time.Instant;

/**
 * Representa un evento de ejecución en la cadena de bloques.
 *
 * <p>Esta clase se utiliza para registrar eventos de ejecución, incluyendo información sobre el
 * método invocado, la duración de la ejecución y si tuvo éxito o no. Los eventos de ejecución se
 * utilizan para rastrear y auditar las operaciones realizadas en la cadena de bloques.
 */

/** Metadata only: never method arguments, SQL parameters, keys or block contents. */
public record ExecutionEvent(
        int sequence,
        Instant timestamp,
        String type,
        String className,
        String method,
        int depth,
        String text,
        String sql,
        Long durationNanos,
        Boolean success) {}
