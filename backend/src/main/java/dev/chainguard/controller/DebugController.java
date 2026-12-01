package dev.chainguard.controller;

import dev.chainguard.exception.NotFoundException;
import dev.chainguard.service.ExecutionObservationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@RequestMapping("/api/debug")
@ConditionalOnProperty(name = "chainguard.debug.enabled", havingValue = "true")
@SecurityRequirement(name = "WriteToken")
@Tag(name = "Depuración", description = "Observaciones reales, temporales y autorizadas del backend local")
public class DebugController {
    private final ExecutionObservationService observations;

    public DebugController(ExecutionObservationService observations) {
        this.observations = observations;
    }

    @GetMapping("/executions/{id}")
    @Operation(summary = "Consultar la ejecución real de una solicitud",
            description = "Envía X-Debug-Id (UUID nuevo) y Bearer en la solicitud que quieres observar. "
                    + "Consulta ese UUID aquí. Máximo 20 capturas, 10000 eventos por captura y 10 minutos. "
                    + "Al alcanzar el límite se omite detalle técnico; las etapas y el resultado final se conservan.")
    public ExecutionObservationService.Snapshot get(@PathVariable UUID id) {
        return observations.get(id);
    }

    @PostMapping("/executions/{id}/commands")
    @Operation(summary = "Avanzar, continuar o cancelar una ejecución pausada",
            description = "Envía el sequence de la pausa actual. NEXT ejecuta una etapa, CONTINUE termina sin más pausas "
                    + "y CANCEL interrumpe antes del commit. Una pausa anterior no se puede reutilizar.")
    public ResponseEntity<Void> command(@PathVariable UUID id, @Valid @RequestBody ControlRequest request) {
        observations.command(id, request.checkpointSequence(), request.command());
        return ResponseEntity.noContent().build();
    }

    public record ControlRequest(
            @NotNull @Min(0) Integer checkpointSequence,
            @NotNull ExecutionObservationService.Command command) {}

    @GetMapping("/sources/{className}")
    @Operation(summary = "Leer el código Java incluido en este build",
            description = "Solo fuentes de controller, service y repository; requiere Bearer.")
    public Source source(@PathVariable String className) throws IOException {
        if (!className.matches("dev\\.chainguard\\.(controller|service|repository)\\.[A-Za-z][A-Za-z0-9]*")) {
            throw new NotFoundException("Source not available");
        }
        ClassPathResource resource = new ClassPathResource(
                "debug-sources/" + className.replace('.', '/') + ".java");
        if (!resource.exists()) {
            throw new NotFoundException("Source not available");
        }
        return new Source(className, resource.getContentAsString(StandardCharsets.UTF_8));
    }

    public record Source(String className, String code) {}
}
