package dev.chainguard.service;

import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Provider;
import java.util.HexFormat;

@Service
public class Sha256Service {
    private final Provider provider;

    public Sha256Service(Provider provider) {
        this.provider = provider;
    }

    public String hash(byte[] input) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256", provider);
            byte[] digest = sha256.digest(input);

            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
