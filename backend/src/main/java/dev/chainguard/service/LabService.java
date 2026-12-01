package dev.chainguard.service;

import dev.chainguard.exception.NotFoundException;
import dev.chainguard.model.Block;
import dev.chainguard.model.Genesis;
import dev.chainguard.model.TraceContext;
import dev.chainguard.repository.BlockRepository;
import dev.chainguard.repository.LabRepository;
import dev.chainguard.repository.TraceRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class LabService {
    private final boolean resetEnabled;
    private final BlockRepository blocks;
    private final LabRepository lab;
    private final BlockCryptography cryptography;
    private final TraceRepository traces;

    public LabService(
            @Value("${chainguard.lab.reset-enabled:false}") boolean resetEnabled,
            BlockRepository blocks,
            LabRepository lab,
            BlockCryptography cryptography,
            TraceRepository traces) {
        this.resetEnabled = resetEnabled;
        this.blocks = blocks;
        this.lab = lab;
        this.cryptography = cryptography;
        this.traces = traces;
    }

    /** Deletes only laboratory history and creates a signed genesis atomically. */
    @Transactional
    public ResetResult reset() {
        if (!resetEnabled) {
            throw new NotFoundException("Laboratory reset is disabled");
        }
        blocks.lockChain();
        long deletedBlocks = lab.clearHistory();
        TraceContext trace = new TraceContext("RESET_LAB");
        Block genesis = cryptography.seal(Genesis.payload(cryptography.keyId()), trace);
        blocks.insert(genesis);
        traces.save(trace);
        return new ResetResult(deletedBlocks, genesis, trace.id());
    }

    public record ResetResult(long deletedBlocks, Block genesis, UUID operationId) {}
}
