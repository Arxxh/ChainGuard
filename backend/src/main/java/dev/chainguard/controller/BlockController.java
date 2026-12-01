package dev.chainguard.controller;

import dev.chainguard.model.Block;
import dev.chainguard.service.BlockchainService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/blocks")
@Tag(name = "Bloques", description = "Creación, consulta e inspección de bloques firmados")
public class BlockController {
    private final BlockchainService blockchain;

    public BlockController(BlockchainService blockchain) {
        this.blockchain = blockchain;
    }

    @GetMapping
    @Operation(
            summary = "Listar bloques",
            description = "Página ordenada por índice, incluido el génesis en la posición 0.")
    public List<Block> list(
            @Parameter(description = "Índice inicial inclusivo")
                    @RequestParam(defaultValue = "0")
                    @Min(0)
                    long from,
            @Parameter(description = "Máximo de bloques por página (1–500)")
                    @RequestParam(defaultValue = "100")
                    @Min(1)
                    @Max(500)
                    int limit) {
        return blockchain.list(from, limit);
    }

    @GetMapping("/{index}")
    @Operation(
            summary = "Inspeccionar un bloque",
            description =
                    "Devuelve datos, fecha UTC, hashes, firma Base64 e identificador de clave pública.")
    public Block get(@PathVariable @Min(0) long index) {
        return blockchain.get(index);
    }

    @PostMapping
    @Operation(
            summary = "Crear y firmar un bloque",
            description =
                    "Envía solamente data como cadena. "
                            + "El servidor asigna índice y fecha, calcula SHA-256 y firma los 32 bytes del hash con Ed25519. "
                            + "Devuelve operationId para consultar las trazas. Esta acción persiste un bloque real.")
    @SecurityRequirement(name = "WriteToken")
    @ApiResponse(
            responseCode = "201",
            description = "Bloque firmado y persistido; Location apunta al nuevo bloque",
            useReturnTypeSchema = true)
    public ResponseEntity<BlockchainService.CreatedBlock> create(
            @Valid @RequestBody CreateBlockRequest request) {
        BlockchainService.CreatedBlock result = blockchain.create(request.data());
        return ResponseEntity.created(URI.create("/api/blocks/" + result.block().index()))
                .body(result);
    }

    @GetMapping("/{index}/verification")
    @Operation(
            summary = "Verificar un bloque y sus antecesores",
            description =
                    "Verifica el prefijo desde el génesis. "
                            + "Distingue fallos locales y dependencia de bloques inválidos; genera trazas persistidas.")
    public BlockchainService.BlockVerificationResult verify(@PathVariable @Min(0) long index) {
        return blockchain.verifyBlock(index);
    }

    public record CreateBlockRequest(
            @Schema(
                            description =
                                    "Texto de 1 a 8000 caracteres UTF-16; sin NUL, Unicode inválido ni solo espacios",
                            example = "Mi primer bloque firmado")
                    @NotBlank
                    @Size(max = 8000)
                    @Pattern(regexp = "[^\\x00]*", message = "Data cannot contain NUL characters")
                    String data) {}
}
