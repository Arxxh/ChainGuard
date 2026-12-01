package dev.chainguard.service;

import static dev.chainguard.model.ValidationReport.Status.*;

import static org.assertj.core.api.Assertions.*;

import dev.chainguard.model.*;
import dev.chainguard.model.TraceContext;
import dev.chainguard.model.ValidationReport;
import dev.chainguard.support.CryptoTestSupport;

import org.junit.jupiter.api.Test;

import java.util.*;

class ChainValidationServiceTest extends CryptoTestSupport {
    private ValidationReport validate(List<Block> chain) {
        return new ChainValidationService(crypto).validate(chain, new TraceContext("TEST"));
    }

    @Test
    void correctChainPassesEveryCheck() {
        var trace = new TraceContext("VERIFY_CHAIN");
        var report = new ChainValidationService(crypto).validate(validChain(), trace);
        assertThat(report.valid()).isTrue();
        assertThat(report.firstInvalidIndex()).isNull();
        assertThat(report.blocks())
                .allSatisfy(
                        b -> {
                            assertThat(b.status()).isEqualTo(VALID);
                            assertThat(b.contentAuthenticated()).isTrue();
                            assertThat(b.checks()).allMatch(ValidationReport.Check::success);
                        });
        assertThat(trace.events())
                .isNotEmpty()
                .allSatisfy(
                        event -> {
                            assertThat(event.durationNanos()).isGreaterThanOrEqualTo(0);
                            assertThat(event.operationId()).isEqualTo(report.operationId());
                            assertThat(event.success()).isTrue();
                            assertThat(event.details())
                                    .doesNotContainKeys("data", "privateKey", "token");
                        });
    }

    @Test
    void alteredDataIdentifiesOriginalBlockAndDependentSuccessorsWithoutChangingSource() {
        List<Block> original = validChain();
        List<Block> altered = new ArrayList<>(original);
        Block b = original.get(1);
        altered.set(
                1,
                new Block(
                        b.index(),
                        b.timestamp(),
                        "tampered",
                        b.previousHash(),
                        b.hash(),
                        b.signature(),
                        b.signerKeyId()));
        var report = validate(altered);
        assertThat(report.valid()).isFalse();
        assertThat(report.firstInvalidIndex()).isEqualTo(1);
        assertThat(report.blocks())
                .extracting(ValidationReport.BlockVerification::status)
                .containsExactly(VALID, INVALID, DEPENDENT);
        assertThat(report.blocks().get(1).contentAuthenticated()).isFalse();
        // The signature still authenticates the OLD stored hash, not the altered data.
        assertThat(report.blocks().get(1).checks())
                .anyMatch(c -> c.type().equals("VERIFY_SIGNATURE") && c.success());
        assertThat(report.blocks().get(2).locallyValid()).isTrue();
        assertThat(report.blocks().get(2).dependsOnInvalidBlock()).isTrue();
        assertThat(report.blocks().get(2).rootProblemIndex()).isEqualTo(1);
        assertThat(validate(original).valid()).isTrue();
    }

    @Test
    void alteredSignatureIsDetectedAndDependencyPropagates() {
        var chain = new ArrayList<>(validChain());
        Block b = chain.get(1);
        byte[] signature = Base64.getDecoder().decode(b.signature());
        signature[0] ^= 1;
        chain.set(
                1,
                new Block(
                        b.index(),
                        b.timestamp(),
                        b.data(),
                        b.previousHash(),
                        b.hash(),
                        Base64.getEncoder().encodeToString(signature),
                        b.signerKeyId()));
        var report = validate(chain);
        assertThat(report.firstInvalidIndex()).isEqualTo(1);
        assertThat(report.blocks().get(1).checks())
                .anyMatch(c -> c.type().equals("VERIFY_SIGNATURE") && !c.success());
        assertThat(report.blocks().get(2).status()).isEqualTo(DEPENDENT);
    }

    @Test
    void resignedNonstandardGenesisIsStillInvalid() {
        Block genesis =
                crypto.seal(
                        new BlockPayload(
                                0,
                                Genesis.TIMESTAMP,
                                "wrong genesis",
                                Genesis.PREVIOUS_HASH,
                                identity.keyId()),
                        new TraceContext("TEST"));
        var report = validate(List.of(genesis));
        assertThat(report.valid()).isFalse();
        assertThat(report.firstInvalidIndex()).isZero();
        assertThat(report.blocks().getFirst().checks())
                .anyMatch(c -> c.type().equals("VERIFY_GENESIS") && !c.success());
    }

    @Test
    void signedWrongLinkAndMissingIndexAreRejected() {
        var original = validChain();
        Block bad =
                crypto.seal(
                        new BlockPayload(
                                2,
                                original.get(1).timestamp(),
                                "bad link",
                                "a".repeat(64),
                                identity.keyId()),
                        new TraceContext("TEST"));
        var report = validate(List.of(original.getFirst(), bad));
        assertThat(report.valid()).isFalse();
        assertThat(report.blocks().getLast().checks())
                .anyMatch(c -> c.type().equals("VERIFY_INDEX") && !c.success());
        assertThat(report.blocks().getLast().checks())
                .anyMatch(c -> c.type().equals("VERIFY_CALCULATED_LINK") && !c.success());
    }

    @Test
    void emptyChainHasNoValidGenesis() {
        assertThat(validate(List.of()).valid()).isFalse();
        assertThat(validate(List.of()).firstInvalidIndex()).isZero();
    }

    @Test
    void unknownSignerCannotAuthenticateContent() {
        var chain = new ArrayList<>(validChain());
        Block b = chain.get(1);
        chain.set(
                1,
                crypto.seal(
                        new BlockPayload(
                                b.index(),
                                b.timestamp(),
                                b.data(),
                                b.previousHash(),
                                "f".repeat(64)),
                        new TraceContext("TEST")));
        var report = validate(chain);
        assertThat(report.blocks().get(1).contentAuthenticated()).isFalse();
        assertThat(report.blocks().get(1).checks())
                .anyMatch(c -> c.type().equals("VERIFY_SIGNATURE") && !c.success());
    }
}
