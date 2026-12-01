package dev.chainguard.config;

import dev.chainguard.service.ExecutionObservationService;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Aspect
@Component
@Order(100)
@ConditionalOnProperty(name = "chainguard.debug.enabled", havingValue = "true")
public class ExecutionObservationAspect {
    private final ExecutionObservationService observations;

    public ExecutionObservationAspect(ExecutionObservationService observations) {
        this.observations = observations;
    }

    @Around("(execution(public * dev.chainguard.controller..*(..))"
            + " || execution(public * dev.chainguard.service..*(..))"
            + " || execution(public * dev.chainguard.repository..*(..)))"
            + " && !within(dev.chainguard.service.ExecutionObservationService)"
            + " && !within(dev.chainguard.controller.DebugController)")
    public Object observe(ProceedingJoinPoint call) throws Throwable {
        if (!observations.active()) {
            return call.proceed();
        }
        observations.enter(call.getSignature().getDeclaringTypeName(), call.getSignature().getName());
        observeCurrentTransaction();
        long started = observations.executionNanos();
        boolean success = false;
        try {
            observations.checkpointForMethod(call.getSignature().getDeclaringTypeName(), call.getSignature().getName());
            Object result = call.proceed();
            if (result instanceof Boolean value) {
                observations.event("METHOD_RESULT", "El método devolvió " + value + ".",
                        null, null, value);
            }
            success = true;
            return result;
        } finally {
            observations.leave(observations.executionNanos() - started, success);
        }
    }

    private void observeCurrentTransaction() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()
                || !TransactionSynchronizationManager.isActualTransactionActive()) {
            return;
        }
        boolean alreadyRegistered = TransactionSynchronizationManager.getSynchronizations().stream()
                .anyMatch(synchronization -> synchronization instanceof ObservedTransaction);
        if (!alreadyRegistered) {
            observations.event("TRANSACTION_ACTIVE", "Spring tiene una transacción activa.", null, null, null);
            TransactionSynchronizationManager.registerSynchronization(new ObservedTransaction());
        }
    }

    private class ObservedTransaction implements TransactionSynchronization {
        @Override
        public void beforeCommit(boolean readOnly) {
            observations.checkpoint("COMMIT_TRANSACTION", "Confirmar la transacción",
                    readOnly ? "Se terminará la transacción de lectura."
                            : "Se ejecutará COMMIT: el bloque y sus trazas quedarán confirmados juntos.");
        }

        @Override
        public void afterCompletion(int status) {
            String type = switch (status) {
                case STATUS_COMMITTED -> "TRANSACTION_COMMIT";
                case STATUS_ROLLED_BACK -> "TRANSACTION_ROLLBACK";
                default -> "TRANSACTION_UNKNOWN";
            };
            String text = switch (status) {
                case STATUS_COMMITTED -> "PostgreSQL confirmó la transacción.";
                case STATUS_ROLLED_BACK -> "La transacción se revirtió; sus cambios no se guardaron.";
                default -> "Spring no pudo confirmar el resultado de la transacción.";
            };
            observations.event(type, text, null, null, status == STATUS_COMMITTED);
        }
    }
}
