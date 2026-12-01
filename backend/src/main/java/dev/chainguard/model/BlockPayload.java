package dev.chainguard.model;

import java.time.Instant;

/** Only these fields are hashed; the hash and signature are deliberately absent. */
public record BlockPayload(
        long index, Instant timestamp, String data, String previousHash, String signerKeyId) {
    public static BlockPayload from(Block block) {
        return new BlockPayload(
                block.index(),
                block.timestamp(),
                block.data(),
                block.previousHash(),
                block.signerKeyId());
    }
}
