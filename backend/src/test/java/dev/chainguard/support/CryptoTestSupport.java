package dev.chainguard.support;

import dev.chainguard.config.KeyProperties;
import dev.chainguard.model.*;
import dev.chainguard.model.TraceContext;
import dev.chainguard.service.*;
import dev.chainguard.service.FileSigningIdentity;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.security.*;
import java.time.Instant;
import java.util.List;

public abstract class CryptoTestSupport {
    @TempDir protected Path directory;
    protected final Provider provider = new BouncyCastleProvider();
    protected final Sha256Service hashes = new Sha256Service(provider);
    protected final Ed25519Service signatures = new Ed25519Service(provider);
    protected final CanonicalBlockEncoder encoder = new CanonicalBlockEncoder();
    protected KeyPair keys;
    protected FileSigningIdentity identity;
    protected BlockCryptography crypto;

    @BeforeEach
    void initializeCrypto() throws Exception {
        keys = KeyPairGenerator.getInstance("Ed25519", provider).generateKeyPair();
        Path privatePath = directory.resolve("private.der");
        Path publicPath = directory.resolve("public.der");
        Files.write(privatePath, keys.getPrivate().getEncoded());
        Files.write(publicPath, keys.getPublic().getEncoded());
        identity =
                new FileSigningIdentity(
                        new KeyProperties(privatePath, publicPath), provider, hashes, signatures);
        crypto = new BlockCryptography(encoder, hashes, identity);
    }

    protected List<Block> validChain() {
        var trace = new TraceContext("TEST");
        Block genesis = crypto.seal(Genesis.payload(identity.keyId()), trace);
        Block one =
                crypto.seal(
                        new BlockPayload(
                                1,
                                Instant.parse("2026-01-02T00:00:00.123456Z"),
                                "primer bloque: áé 🔒",
                                genesis.hash(),
                                identity.keyId()),
                        trace);
        Block two =
                crypto.seal(
                        new BlockPayload(
                                2,
                                Instant.parse("2026-01-03T00:00:00Z"),
                                "segundo bloque",
                                one.hash(),
                                identity.keyId()),
                        trace);
        return List.of(genesis, one, two);
    }
}
