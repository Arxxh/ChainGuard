package dev.chainguard.service;

import dev.chainguard.config.KeyProperties;

import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;

@Component
public class FileSigningIdentity {
    private final PrivateKey privateKey;
    private final PublicKey publicKey;
    private final String keyId;
    private final Ed25519Service signatures;

    public FileSigningIdentity(
            KeyProperties properties,
            Provider provider,
            Sha256Service hashes,
            Ed25519Service signatures) {
        this.signatures = signatures;
        byte[] privateBytes = null;
        try {
            KeyFactory factory = KeyFactory.getInstance("Ed25519", provider);
            privateBytes = Files.readAllBytes(properties.privateKeyPath());
            privateKey = factory.generatePrivate(new PKCS8EncodedKeySpec(privateBytes));
            publicKey =
                    factory.generatePublic(
                            new X509EncodedKeySpec(Files.readAllBytes(properties.publicKeyPath())));
            keyId = hashes.hash(publicKey.getEncoded());
            String probe =
                    hashes.hash(
                            "ChainGuard identity check"
                                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (!signatures.verify(probe, signatures.sign(probe, privateKey), publicKey)) {
                throw new IllegalStateException("Signing key pair does not match");
            }
        } catch (Exception e) {
            // Do not propagate file contents, provider diagnostics or key material to logs/API.
            throw new IllegalStateException("Cannot load matching external Ed25519 signing keys");
        } finally {
            if (privateBytes != null) {
                Arrays.fill(privateBytes, (byte) 0);
            }
        }
    }

    public String keyId() {
        return keyId;
    }

    public String publicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    public String sign(String hash) {
        return signatures.sign(hash, privateKey);
    }

    public boolean verify(String signerKeyId, String hash, String signature) {
        return keyId.equals(signerKeyId) && signatures.verify(hash, signature, publicKey);
    }
}
