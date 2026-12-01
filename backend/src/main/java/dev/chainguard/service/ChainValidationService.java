package dev.chainguard.service;

import dev.chainguard.model.Block;
import dev.chainguard.model.BlockPayload;
import dev.chainguard.model.Genesis;
import dev.chainguard.model.TraceContext;
import dev.chainguard.model.ValidationReport;
import dev.chainguard.model.ValidationReport.BlockVerification;
import dev.chainguard.model.ValidationReport.Check;
import dev.chainguard.model.ValidationReport.FailureOrigin;
import dev.chainguard.model.ValidationReport.Status;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Service
public class ChainValidationService {
    private final BlockCryptography crypto;

    public ChainValidationService(BlockCryptography crypto) {
        this.crypto = crypto;
    }

    /** Verifica una copia ordenada de la cadena sin modificar los bloques guardados. */
    public ValidationReport validate(List<Block> chain, TraceContext trace) {
        List<BlockVerification> results = new ArrayList<>();
        Long firstInvalid = null;
        Block previous = null;
        String previousCalculatedHash = null;
        boolean previousHashValid = true;
        for (int position = 0; position < chain.size(); position++) {
            Block block = chain.get(position);
            List<Check> checks = new ArrayList<>();
            long expectedIndex = position;
            check(
                    block,
                    trace,
                    checks,
                    "VERIFY_INDEX",
                    "STRUCTURE",
                    FailureOrigin.LOCAL,
                    () -> block.index() == expectedIndex);
            if (position == 0) {
                check(
                        block,
                        trace,
                        checks,
                        "VERIFY_GENESIS",
                        "STRUCTURE",
                        FailureOrigin.LOCAL,
                        () -> BlockPayload.from(block).equals(Genesis.payload(crypto.keyId())));
            }
            String calculated = crypto.hash(BlockPayload.from(block), trace);
            boolean hashValid =
                    check(
                            block,
                            trace,
                            checks,
                            "VERIFY_HASH",
                            "SHA-256",
                            FailureOrigin.LOCAL,
                            () -> calculated.equals(block.hash()));
            boolean signatureValid = crypto.verifySignature(block, trace);
            FailureOrigin signatureFailureOrigin = null;
            if (!signatureValid) {
                signatureFailureOrigin = FailureOrigin.LOCAL;
            }

            checks.add(
                    new Check(
                            "VERIFY_SIGNATURE", "Ed25519", signatureValid, signatureFailureOrigin));
            if (previous != null) {
                String storedPrevious = previous.hash();
                String calculatedPrevious = previousCalculatedHash;
                FailureOrigin origin = FailureOrigin.DEPENDENCY;
                if (previousHashValid) {
                    origin = FailureOrigin.LOCAL;
                }
                check(
                        block,
                        trace,
                        checks,
                        "VERIFY_STORED_LINK",
                        "SHA-256",
                        origin,
                        () -> block.previousHash().equals(storedPrevious));
                check(
                        block,
                        trace,
                        checks,
                        "VERIFY_CALCULATED_LINK",
                        "SHA-256",
                        origin,
                        () -> block.previousHash().equals(calculatedPrevious));
            }
            boolean locallyValid = true;
            for (Check verification : checks) {
                if (!verification.success()
                        && verification.failureOrigin() == FailureOrigin.LOCAL) {
                    locallyValid = false;
                    break;
                }
            }

            boolean dependent = firstInvalid != null;
            if (!locallyValid && firstInvalid == null) {
                firstInvalid = block.index();
            }

            // Un bloque puede ser correcto por sí mismo y depender de un antecesor inválido.
            Status status;
            if (!locallyValid) {
                status = Status.INVALID;
            } else if (dependent) {
                status = Status.DEPENDENT;
            } else {
                status = Status.VALID;
            }
            results.add(
                    new BlockVerification(
                            block.index(),
                            status,
                            locallyValid,
                            dependent,
                            firstInvalid,
                            calculated,
                            hashValid && signatureValid,
                            List.copyOf(checks)));
            previous = block;
            previousCalculatedHash = calculated;
            previousHashValid = hashValid;
        }
        // Una cadena vacía es inválida porque falta el bloque génesis.
        if (chain.isEmpty()) {
            firstInvalid = 0L;
        }
        return new ValidationReport(
                trace.id(), firstInvalid == null, firstInvalid, List.copyOf(results));
    }

    private boolean check(
            Block block,
            TraceContext trace,
            List<Check> checks,
            String type,
            String algorithm,
            FailureOrigin origin,
            Supplier<Boolean> action) {
        boolean valid =
                trace.measure(
                        block.index(), algorithm, type, Map.of(), action, Boolean.TRUE::equals);
        FailureOrigin failureOrigin = null;
        if (!valid) {
            failureOrigin = origin;
        }

        checks.add(new Check(type, algorithm, valid, failureOrigin));
        return valid;
    }
}
