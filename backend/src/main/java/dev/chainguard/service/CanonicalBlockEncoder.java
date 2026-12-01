package dev.chainguard.service;

import dev.chainguard.model.BlockPayload;

import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoUnit;

@Component
public class CanonicalBlockEncoder {
    private static final DateTimeFormatter UTC_MICROS =
            new DateTimeFormatterBuilder().appendInstant(6).toFormatter();

    public byte[] encode(BlockPayload payload) {
        if (!payload.timestamp().equals(payload.timestamp().truncatedTo(ChronoUnit.MICROS))) {
            throw new IllegalArgumentException("Timestamp must have microsecond precision");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.write("ChainGuard:block:v1\0".getBytes(StandardCharsets.US_ASCII));
            out.writeLong(payload.index());
            writeString(out, UTC_MICROS.format(payload.timestamp()));
            writeString(out, payload.data());
            writeString(out, payload.previousHash());
            writeString(out, payload.signerKeyId());
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot encode canonical payload", e);
        }
    }

    private void writeString(DataOutputStream out, String value) throws IOException {
        try {
            ByteBuffer encoded =
                    StandardCharsets.UTF_8
                            .newEncoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .encode(CharBuffer.wrap(value));
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            out.writeInt(bytes.length);
            out.write(bytes);
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Data must contain valid Unicode", e);
        }
    }
}
