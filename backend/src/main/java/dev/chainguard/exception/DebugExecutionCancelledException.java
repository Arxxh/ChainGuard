package dev.chainguard.exception;

public class DebugExecutionCancelledException extends RuntimeException {
    private final boolean timedOut;

    public DebugExecutionCancelledException(boolean timedOut) {
        super(timedOut
                ? "La depuración venció por tiempo de espera y se canceló."
                : "La depuración fue cancelada antes de confirmar la transacción.");
        this.timedOut = timedOut;
    }

    public boolean timedOut() {
        return timedOut;
    }
}
