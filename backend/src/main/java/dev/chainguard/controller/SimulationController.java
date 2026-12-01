package dev.chainguard.controller;

import dev.chainguard.model.SimulationResult;
import dev.chainguard.service.SimulationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/simulations")
@Tag(
        name = "Simulaciones",
        description = "Alteraciones controladas sobre copias temporales de la cadena")
public class SimulationController {

    private final SimulationService simulations;

    public SimulationController(SimulationService simulations) {
        this.simulations = simulations;
    }

    @PostMapping("/tamper")
    @SecurityRequirement(name = "WriteToken")
    @Operation(
            summary = "Demostrar la detección de una alteración",
            description =
                    "Verifica la cadena original y cambia los datos del bloque indicado en una copia en memoria. "
                            + "Devuelve el bloque antes y después, ambos reportes y sus operationId. "
                            + "El hash y la firma de la copia se conservan para demostrar el fallo de integridad. "
                            + "Los bloques guardados no se modifican; solamente se persisten trazas de la demostración.")
    @ApiResponse(
            responseCode = "200",
            description = "Comparación de la cadena válida y la copia alterada",
            useReturnTypeSchema = true)
    @ApiResponse(
            responseCode = "404",
            description = "El bloque indicado no existe",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(ref = "#/components/schemas/ApiProblem")))
    public SimulationResult simulate(@Valid @RequestBody TamperRequest request) {
        return simulations.simulateDataTampering(request.index(), request.data());
    }

    public record TamperRequest(
            @NotNull
                    @Min(0)
                    @Schema(
                            description = "Índice de un bloque existente, incluido el génesis",
                            example = "1")
                    Long index,
            @NotBlank
                    @Size(max = 8000)
                    @Pattern(regexp = "[^\\x00]*", message = "Data cannot contain NUL characters")
                    @Schema(
                            description = "Datos diferentes a los originales",
                            example = "Transferencia alterada: $900")
                    String data) {}
}
