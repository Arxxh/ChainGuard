package dev.chainguard.service;

import static org.assertj.core.api.Assertions.*;

import dev.chainguard.config.KeyProperties;
import dev.chainguard.model.*;
import dev.chainguard.model.TraceContext;
import dev.chainguard.support.CryptoTestSupport;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.*;

class CryptographyTest extends CryptoTestSupport {
    @Test
    void identicalInputHasSameSha256AndMatchesKnownVector() {
        byte[] input = "abc".getBytes(StandardCharsets.UTF_8);
        assertThat(hashes.hash(input))
                .isEqualTo(hashes.hash(input))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void changingDataChangesBlockHash() {
        var original = Genesis.payload(identity.keyId());
        var changed =
                new BlockPayload(
                        original.index(),
                        original.timestamp(),
                        "modified",
                        original.previousHash(),
                        original.signerKeyId());
        assertThat(hashes.hash(encoder.encode(original)))
                .isNotEqualTo(hashes.hash(encoder.encode(changed)));
    }

    @Test
    void validSignatureVerifiesWithBcAndIndependentJdkProvider() throws Exception {
        String hash = hashes.hash("message".getBytes(StandardCharsets.UTF_8));
        String signature = signatures.sign(hash, keys.getPrivate());
        assertThat(signatures.verify(hash, signature, keys.getPublic())).isTrue();
        var jdk = Signature.getInstance("Ed25519", "SunEC");
        var publicKey =
                java.security.KeyFactory.getInstance("Ed25519", "SunEC")
                        .generatePublic(
                                new java.security.spec.X509EncodedKeySpec(
                                        keys.getPublic().getEncoded()));
        jdk.initVerify(publicKey);
        jdk.update(HexFormat.of().parseHex(hash));
        assertThat(jdk.verify(Base64.getDecoder().decode(signature))).isTrue();
    }

    @Test
    void alteredSignatureWrongKeyAndMalformedInputsFail() throws Exception {
        String hash = hashes.hash(new byte[] {1});
        String signature = signatures.sign(hash, keys.getPrivate());
        byte[] altered = Base64.getDecoder().decode(signature);
        altered[20] ^= 1;
        assertThat(
                        signatures.verify(
                                hash,
                                Base64.getEncoder().encodeToString(altered),
                                keys.getPublic()))
                .isFalse();
        var other = KeyPairGenerator.getInstance("Ed25519", provider).generateKeyPair();
        assertThat(signatures.verify(hash, signature, other.getPublic())).isFalse();
        assertThat(signatures.verify(hash, "not base64!", keys.getPublic())).isFalse();
        assertThat(signatures.verify("00", signature, keys.getPublic())).isFalse();
        assertThat(signatures.verify(hashes.hash(new byte[] {2}), signature, keys.getPublic()))
                .isFalse();
    }

    @Test
    void canonicalBytesHaveFixedFormatAndLengthPrefixes() {
        var payload = new BlockPayload(1, Instant.parse("2026-01-01T00:00:00Z"), "á", "a", "b");
        // Independent byte-level fixture: magic, int64 index, int32 UTF-8 byte lengths.
        String expected =
                "436861696e47756172643a626c6f636b3a763100"
                        + "0000000000000001"
                        + "0000001b"
                        + HexFormat.of()
                                .formatHex(
                                        "2026-01-01T00:00:00.000000Z"
                                                .getBytes(StandardCharsets.UTF_8))
                        + "00000002c3a1"
                        + "0000000161"
                        + "0000000162";
        assertThat(HexFormat.of().formatHex(encoder.encode(payload))).isEqualTo(expected);
    }

    @Test
    void genesisIsReproducibleForTheSameIdentity() {
        Block first = crypto.seal(Genesis.payload(identity.keyId()), new TraceContext("TEST"));
        Block second = crypto.seal(Genesis.payload(identity.keyId()), new TraceContext("TEST"));
        assertThat(first).isEqualTo(second);
        assertThat(encoder.encode(BlockPayload.from(first)))
                .isEqualTo(encoder.encode(BlockPayload.from(second)));
    }

    @Test
    void rejectsLossyTimestampAndInvalidUnicode() {
        var nanos =
                new BlockPayload(
                        1, Instant.parse("2026-01-01T00:00:00.123456789Z"), "ok", "a", "b");
        assertThatIllegalArgumentException().isThrownBy(() -> encoder.encode(nanos));
        var invalid = new BlockPayload(1, Genesis.TIMESTAMP, "\uD800", "a", "b");
        assertThatIllegalArgumentException().isThrownBy(() -> encoder.encode(invalid));
    }

    @Test
    void refusesMismatchedExternalKeys() throws Exception {
        var other = KeyPairGenerator.getInstance("Ed25519", provider).generateKeyPair();
        Files.write(directory.resolve("other.der"), other.getPublic().getEncoded());
        assertThatIllegalStateException()
                .isThrownBy(
                        () ->
                                new FileSigningIdentity(
                                        new KeyProperties(
                                                directory.resolve("private.der"),
                                                directory.resolve("other.der")),
                                        provider,
                                        hashes,
                                        signatures));
    }
}
