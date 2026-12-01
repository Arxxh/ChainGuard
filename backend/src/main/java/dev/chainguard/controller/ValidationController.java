package dev.chainguard.controller;

import dev.chainguard.model.ValidationReport;
import dev.chainguard.service.BlockchainService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chain")
@Tag(name = "Cadena", description = "Integridad y autenticidad de la cadena completa")
public class ValidationController {
    private final BlockchainService blockchain;

    public ValidationController(BlockchainService blockchain) {
        this.blockchain = blockchain;
    }

    @GetMapping("/verify")
    @Operation(
            summary = "Verificar toda la cadena",
            description =
                    "Recalcula hashes y verifica génesis, índices, enlaces y firmas. "
                            + "Devuelve valid, firstInvalidIndex y estados VALID, INVALID o DEPENDENT por bloque. "
                            + "contentAuthenticated exige hash y firma válidos. Guarda trazas consultables mediante operationId.")
    public ValidationReport verify() {
        return blockchain.verifyChain();
    }
}
