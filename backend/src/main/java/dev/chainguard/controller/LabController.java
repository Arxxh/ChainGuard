package dev.chainguard.controller;

import dev.chainguard.service.LabService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/lab")
@ConditionalOnProperty(name = "chainguard.lab.reset-enabled", havingValue = "true")
@Tag(name = "Laboratorio", description = "Reinicio explícito del historial de pruebas local")
public class LabController {
    private final LabService lab;

    public LabController(LabService lab) {
        this.lab = lab;
    }

    @PostMapping("/reset")
    @SecurityRequirement(name = "WriteToken")
    @Operation(
            summary = "Borrar el historial del laboratorio y recrear el génesis",
            description = "Elimina los bloques y las trazas anteriores de PostgreSQL en una "
                    + "transacción. Recrea el génesis firmado y registra el reinicio. "
                    + "El siguiente bloque tendrá índice 1. Conserva las claves externas "
                    + "y la telemetría de Jaeger/Prometheus. Solo existe si LAB_RESET_ENABLED=true.")
    public LabService.ResetResult reset(@Valid @RequestBody ResetRequest request) {
        return lab.reset();
    }

    public record ResetRequest(
            @NotBlank @Pattern(regexp = "RESET_CHAIN") String confirmation) {}
}
