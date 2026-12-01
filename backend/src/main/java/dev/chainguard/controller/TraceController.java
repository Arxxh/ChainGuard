package dev.chainguard.controller;

import dev.chainguard.repository.TraceRepository;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/operations")
@Tag(name = "Trazabilidad", description = "Operaciones criptográficas ejecutadas por el backend")
public class TraceController {
    private final TraceRepository traces;

    public TraceController(TraceRepository traces) {
        this.traces = traces;
    }

    @GetMapping("/{id}/trace")
    @Operation(
            summary = "Consultar trazas de una operación",
            description =
                    "Usa el UUID operationId devuelto al crear o verificar. "
                            + "Incluye algoritmo, resultado, bloque, fecha UTC y duración en nanosegundos, sin secretos ni contenido del bloque.")
    public TraceRepository.OperationTrace get(@PathVariable UUID id) {
        return traces.get(id);
    }
}
