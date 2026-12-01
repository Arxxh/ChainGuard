package dev.chainguard.controller;

import dev.chainguard.exception.NotFoundException;
import dev.chainguard.service.FileSigningIdentity;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/keys")
@Tag(name = "Claves públicas", description = "Identidad verificadora Ed25519")
public class PublicKeyController {
    private final FileSigningIdentity identity;

    public PublicKeyController(FileSigningIdentity identity) {
        this.identity = identity;
    }

    @GetMapping("/{keyId}")
    @Operation(
            summary = "Consultar la clave pública de firma",
            description =
                    "Usa signerKeyId de un bloque. "
                            + "Devuelve SubjectPublicKeyInfo DER en Base64 para verificación independiente; nunca devuelve la clave privada.")
    public PublicKeyResponse get(@PathVariable String keyId) {
        if (!identity.keyId().equals(keyId)) {
            throw new NotFoundException("Public key not found");
        }
        return new PublicKeyResponse(
                keyId,
                "Ed25519",
                "X.509 SubjectPublicKeyInfo DER / Base64",
                identity.publicKeyBase64());
    }

    public record PublicKeyResponse(
            String signerKeyId, String algorithm, String encoding, String publicKey) {}
}
