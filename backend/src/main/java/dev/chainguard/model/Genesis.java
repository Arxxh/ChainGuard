package dev.chainguard.model;

import java.time.Instant;


/**
 * Representa el bloque génesis de la cadena de bloques.
 *
 * <p>El bloque génesis es el primer bloque de la cadena y tiene un contenido fijo y reproducible.
 * Este bloque se utiliza para inicializar la cadena de bloques y establecer la identidad de firma
 * inicial. No tiene un hash previo, ya que es el primer bloque.
 */
public final class Genesis {
    public static final Instant TIMESTAMP = Instant.parse("2026-01-01T00:00:00Z");
    public static final String DATA = "ChainGuard genesis v1"; // contenido del bloque génesis
    public static final String PREVIOUS_HASH = "0".repeat(64);

    private Genesis() {}

    /** Reproducible for a given external signing identity; no universal private key. */
    public static BlockPayload payload(String signerKeyId) {
        return new BlockPayload(0, TIMESTAMP, DATA, PREVIOUS_HASH, signerKeyId);
    }
}
