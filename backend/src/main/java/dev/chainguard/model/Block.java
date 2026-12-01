package dev.chainguard.model;

import java.time.Instant;

/** Immutable persisted value. data is a UTF-8 string, not an arbitrary JSON object. */
public record Block(
        long index, // índice del bloque en la cadena
        Instant timestamp, // tiempo de creación del bloque
        String data, // contenido del bloque, en formato UTF-8
        String previousHash, // hash anterior
        String hash, // hash actual
        String signature, // firma del bloque
        String signerKeyId) {} // id de la clave del firmante
