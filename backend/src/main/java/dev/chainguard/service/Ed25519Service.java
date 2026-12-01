package dev.chainguard.service;

import org.springframework.stereotype.Service;

import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class Ed25519Service {
    private final Provider provider;

    public Ed25519Service(Provider provider) {
        this.provider = provider;
    }

    /** Signs the 32 digest bytes, not their 64-character hexadecimal representation. */
    public String sign(String hash, PrivateKey privateKey) {
        try {
            Signature signer = Signature.getInstance("Ed25519", provider);
            signer.initSign(privateKey);
            signer.update(HexFormat.of().parseHex(hash));
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ed25519 signing failed", e);
        }
    }

    public boolean verify(String hash, String signature, PublicKey publicKey) {
        if (hash == null || !hash.matches("[0-9a-f]{64}") || signature == null) {
            return false;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(signature);
            if (decoded.length != 64) {
                return false;
            }

            Signature verifier = Signature.getInstance("Ed25519", provider);
            verifier.initVerify(publicKey);
            verifier.update(HexFormat.of().parseHex(hash));
            return verifier.verify(decoded);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }
}
