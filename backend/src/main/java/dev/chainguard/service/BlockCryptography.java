package dev.chainguard.service;

import dev.chainguard.model.Block;
import dev.chainguard.model.BlockPayload;
import dev.chainguard.model.TraceContext;

import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class BlockCryptography {
    private final CanonicalBlockEncoder encoder;
    private final Sha256Service hashes;
    private final FileSigningIdentity identity;

    public BlockCryptography(
            CanonicalBlockEncoder encoder, Sha256Service hashes, FileSigningIdentity identity) {
        this.encoder = encoder;
        this.hashes = hashes;
        this.identity = identity;
    }

    public String keyId() {
        return identity.keyId();
    }

    public String hash(BlockPayload payload, TraceContext trace) {
        return trace.measure(
                payload.index(),
                "SHA-256",
                "CALCULATE_HASH",
                Map.of("encoding", "ChainGuard:block:v1", "provider", "BC"),
                () -> hashes.hash(encoder.encode(payload)),
                result -> true);
    }

    public Block seal(BlockPayload payload, TraceContext trace) {
        String hash = hash(payload, trace);
        String signature =
                trace.measure(
                        payload.index(),
                        "Ed25519",
                        "SIGN_HASH",
                        Map.of(
                                "signerKeyId",
                                identity.keyId(),
                                "input",
                                "32 digest bytes",
                                "provider",
                                "BC"),
                        () -> identity.sign(hash),
                        result -> true);
        return new Block(
                payload.index(),
                payload.timestamp(),
                payload.data(),
                payload.previousHash(),
                hash,
                signature,
                payload.signerKeyId());
    }

    public boolean verifySignature(Block block, TraceContext trace) {
        return trace.measure(
                block.index(),
                "Ed25519",
                "VERIFY_SIGNATURE",
                Map.of(
                        "signerKeyId",
                        block.signerKeyId(),
                        "input",
                        "stored hash digest bytes",
                        "provider",
                        "BC"),
                () -> identity.verify(block.signerKeyId(), block.hash(), block.signature()),
                Boolean.TRUE::equals);
    }
}
