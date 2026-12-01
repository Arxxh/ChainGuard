package dev.chainguard.service;

import dev.chainguard.exception.ConflictException;
import dev.chainguard.model.Block;
import dev.chainguard.model.SimulationResult;
import dev.chainguard.model.TraceContext;
import dev.chainguard.model.ValidationReport;
import dev.chainguard.repository.BlockRepository;
import dev.chainguard.repository.TraceRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class SimulationService {

    private final BlockRepository blocks;
    private final ChainValidationService validation;
    private final TraceRepository traces;

    public SimulationService(
            BlockRepository blocks, ChainValidationService validation, TraceRepository traces) {
        this.blocks = blocks;
        this.validation = validation;
        this.traces = traces;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public SimulationResult simulateDataTampering(long index, String alteredData) {
        Block originalBlock = blocks.get(index);

        if (originalBlock.data().equals(alteredData)) {
            throw new IllegalArgumentException(
                    "Simulation data must differ from the original data");
        }

        List<Block> originalChain = blocks.all();
        TraceContext originalTrace = new TraceContext("VERIFY_CHAIN_BEFORE_SIMULATION");
        ValidationReport originalVerification = validation.validate(originalChain, originalTrace);

        if (!originalVerification.valid()) {
            throw new ConflictException("Simulation requires a valid original chain");
        }

        // Solo cambian los datos de una copia en memoria. Se conservan el hash y la firma
        // originales.
        Block alteredBlock =
                new Block(
                        originalBlock.index(),
                        originalBlock.timestamp(),
                        alteredData,
                        originalBlock.previousHash(),
                        originalBlock.hash(),
                        originalBlock.signature(),
                        originalBlock.signerKeyId());

        List<Block> simulatedChain = new ArrayList<>(originalChain);
        int blockPosition = originalChain.indexOf(originalBlock);
        simulatedChain.set(blockPosition, alteredBlock);

        TraceContext simulationTrace = new TraceContext("SIMULATE_DATA_TAMPERING");
        ValidationReport simulatedVerification =
                validation.validate(simulatedChain, simulationTrace);

        // Se guardan las trazas de la demostración, nunca el bloque alterado.
        traces.save(originalTrace);
        traces.save(simulationTrace);

        return new SimulationResult(
                simulationTrace.id(),
                originalBlock,
                alteredBlock,
                originalVerification,
                simulatedVerification);
    }
}
