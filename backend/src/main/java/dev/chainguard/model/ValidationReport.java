package dev.chainguard.model;

import java.util.List;
import java.util.UUID;

public record ValidationReport(
        UUID operationId, boolean valid, Long firstInvalidIndex, List<BlockVerification> blocks) {
    public enum Status {
        VALID,
        INVALID,
        DEPENDENT
    }

    public enum FailureOrigin {
        LOCAL,
        DEPENDENCY
    }

    public record Check(
            String type, String algorithm, boolean success, FailureOrigin failureOrigin) {}

    public record BlockVerification(
            long index,
            Status status,
            boolean locallyValid,
            boolean dependsOnInvalidBlock,
            Long rootProblemIndex,
            String calculatedHash,
            boolean contentAuthenticated,
            List<Check> checks) {}
}
