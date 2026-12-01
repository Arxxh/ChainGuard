package dev.chainguard.service;

import dev.chainguard.exception.ConflictException;
import dev.chainguard.model.Block;
import dev.chainguard.model.BlockPayload;
import dev.chainguard.model.Genesis;
import dev.chainguard.model.TraceContext;
import dev.chainguard.model.ValidationReport;
import dev.chainguard.repository.BlockRepository;
import dev.chainguard.repository.TraceRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;


/**
 * Coordina las operaciones en la cadena de bloques.
 *
 * <p>Esta clase es responsable de coordinar las operaciones en la cadena de bloques, incluyendo la
 * creación de bloques, la verificación de la cadena y la inicialización del bloque génesis. Se
 * asegura de que todas las operaciones se realicen de manera segura y consistente, utilizando
 * transacciones para mantener la integridad de los datos.
 */

@Service
public class BlockchainService {
    private final BlockRepository blocks;
    private final BlockCryptography crypto;
    private final ChainValidationService validation;
    private final TraceRepository traces;

    public BlockchainService(
            BlockRepository blocks,
            BlockCryptography crypto,
            ChainValidationService validation,
            TraceRepository traces) {
        this.blocks = blocks;
        this.crypto = crypto;
        this.validation = validation;
        this.traces = traces;
    }

    @Transactional
    public void initializeGenesis() {
        blocks.lockChain();
        if (blocks.page(0, 1).isEmpty()) {
            TraceContext trace = new TraceContext("CREATE_GENESIS");
            blocks.insert(crypto.seal(Genesis.payload(crypto.keyId()), trace));
            traces.save(trace);
        } else {
            // El historial existente debe corresponder a la misma identidad de firma.
            ValidationReport report =
                    validation.validate(List.of(blocks.get(0)), new TraceContext("STARTUP_CHECK"));
            if (!report.valid()) {
                throw new IllegalStateException(
                        "Existing genesis or external signing identity is invalid");
            }
        }
    }

    @Transactional
    public CreatedBlock create(String data) {
        blocks.lockChain();
        List<Block> chain = blocks.all();
        TraceContext trace = new TraceContext("CREATE_BLOCK");
        if (!validation.validate(chain, trace).valid()) {
            throw new ConflictException("Cannot append to an invalid chain");
        }
        Block previous = chain.getLast();
        BlockPayload payload =
                new BlockPayload(
                        Math.addExact(previous.index(), 1),
                        Instant.now().truncatedTo(ChronoUnit.MICROS),
                        data,
                        previous.hash(),
                        crypto.keyId());
        Block block = crypto.seal(payload, trace);
        blocks.insert(block);
        traces.save(trace);
        return new CreatedBlock(trace.id(), block);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ValidationReport verifyChain() {
        TraceContext trace = new TraceContext("VERIFY_CHAIN");
        ValidationReport report = validation.validate(blocks.all(), trace);
        traces.save(trace);
        return report;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public BlockVerificationResult verifyBlock(long index) {
        // Primero se comprueba que exista el bloque solicitado.
        blocks.get(index);
        TraceContext trace = new TraceContext("VERIFY_BLOCK");
        ValidationReport report = validation.validate(blocks.through(index), trace);
        traces.save(trace);
        return new BlockVerificationResult(
                trace.id(), report.firstInvalidIndex(), report.blocks().getLast());
    }

    @Transactional(readOnly = true)
    public List<Block> list(long from, int limit) {
        return blocks.page(from, limit);
    }

    @Transactional(readOnly = true)
    public Block get(long index) {
        return blocks.get(index);
    }

    public record CreatedBlock(UUID operationId, Block block) {}

    public record BlockVerificationResult(
            UUID operationId, Long firstInvalidIndex, ValidationReport.BlockVerification block) {}
}
