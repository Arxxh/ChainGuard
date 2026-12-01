package dev.chainguard.service;

import dev.chainguard.exception.ConflictException;
import dev.chainguard.exception.NotFoundException;
import dev.chainguard.exception.DebugExecutionCancelledException;
import dev.chainguard.model.ExecutionEvent;
import io.opentelemetry.api.trace.Span;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bounded, temporary observations of opt-in synchronous HTTP requests. */
@Service
public class ExecutionObservationService {
    private static final int MAX_SESSIONS = 20;
    static final int MAX_EVENTS = 10000;
    private static final Duration RETENTION = Duration.ofMinutes(10);
    private static final Duration MAX_STEP_DURATION = Duration.ofMinutes(4);
    private final Duration pauseTimeout;

    private final Map<UUID, Capture> captures = new LinkedHashMap<>();
    private final ThreadLocal<Capture> current = new ThreadLocal<>();

    public ExecutionObservationService() {
        this(Duration.ofMinutes(2));
    }

    ExecutionObservationService(Duration pauseTimeout) {
        this.pauseTimeout = pauseTimeout;
    }

    public void start(UUID id, String request) {
        start(id, request, false);
    }

    public synchronized void start(UUID id, String request, boolean stepMode) {
        Instant cutoff = Instant.now().minus(RETENTION);
        captures.values().removeIf(capture -> capture.finished && capture.finishedAt.isBefore(cutoff));
        if (captures.containsKey(id)) {
            throw new ConflictException("Debug identifier already used");
        }
        if (stepMode && captures.values().stream().anyMatch(capture -> capture.stepMode && !capture.finished)) {
            throw new ConflictException("Another step-by-step execution is still active");
        }
        if (captures.size() >= MAX_SESSIONS) {
            UUID oldestFinished = captures.entrySet().stream()
                    .filter(entry -> entry.getValue().finished)
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElseThrow(() -> new ConflictException("All debug capture slots are busy"));
            captures.remove(oldestFinished);
        }
        Capture capture = new Capture(id, request, stepMode);
        captures.put(id, capture);
        current.set(capture);
        event("HTTP_START", "La solicitud llegó a Spring Boot.", null, null, null);
    }

    public boolean active() {
        return current.get() != null;
    }

    /** Monotonic execution clock: operator waiting time is excluded from method durations. */
    public long executionNanos() {
        Capture capture = current.get();
        return System.nanoTime() - (capture == null ? 0 : capture.pausedNanos);
    }

    public void checkpointForMethod(String className, String method) {
        String operation = className.substring(className.lastIndexOf('.') + 1) + "." + method;
        switch (operation) {
            case "BlockRepository.lockChain" -> checkpoint("LOCK_CHAIN", "Coordinar la escritura",
                    "Se solicitará el bloqueo que evita crear bloques simultáneos con referencias inconsistentes.");
            case "BlockRepository.all", "BlockRepository.page", "BlockRepository.get", "BlockRepository.through" ->
                    checkpoint("READ_CHAIN", "Leer la cadena",
                            "Se consultarán los bloques guardados en PostgreSQL.");
            case "ChainValidationService.validate" -> checkpoint("VALIDATE_CHAIN", "Validar los bloques anteriores",
                    "Se comprobarán sus hashes, enlaces y firmas. Las comprobaciones internas se ejecutan juntas.");
            case "BlockCryptography.seal" -> checkpoint("SEAL_BLOCK", "Calcular el hash y firmar",
                    "Se codificará el nuevo bloque, se calculará SHA-256 y se firmará su hash con Ed25519.");
            case "BlockRepository.insert" -> checkpoint("INSERT_BLOCK", "Insertar el nuevo bloque",
                    "Se insertará el bloque en la transacción. Aún no quedará confirmado.");
            case "TraceRepository.save" -> checkpoint("SAVE_TRACES", "Guardar las trazas",
                    "Se guardará el registro de las operaciones criptográficas, sin una pausa por cada fila.");
            default -> {
                // Internal helpers remain observable, but do not require another click.
            }
        }
    }

    /** The request thread really waits here; control requests use another HTTP thread. */
    public void checkpoint(String phase, String title, String description) {
        Capture capture = current.get();
        if (capture == null || !capture.stepMode || capture.runToEnd) {
            return;
        }
        synchronized (capture) {
            long pauseStarted = System.nanoTime();
            long remainingSession = MAX_STEP_DURATION.toNanos() - (pauseStarted - capture.startedNanos);
            long allowedWait = Math.min(pauseTimeout.toNanos(), remainingSession);
            long deadline = pauseStarted + Math.max(0, allowedWait);
            int sequence = capture.nextSequence;
            event("STEP_READY", title + ". " + description, null, null, null);
            capture.pause = new PausePoint(sequence, ++capture.stageCount, phase, title, description,
                    Instant.now().plusNanos(Math.max(0, allowedWait)),
                    TransactionSynchronizationManager.isActualTransactionActive());
            try {
                while (capture.pause != null && !capture.cancelled) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0) {
                        capture.cancelled = true;
                        capture.timedOut = true;
                        break;
                    }
                    java.util.concurrent.TimeUnit.NANOSECONDS.timedWait(capture, remaining);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                capture.cancelled = true;
            } finally {
                capture.pausedNanos += System.nanoTime() - pauseStarted;
                capture.pause = null;
            }
            if (capture.cancelled) {
                throw new DebugExecutionCancelledException(capture.timedOut);
            }
        }
    }

    public void command(UUID id, int checkpointSequence, Command command) {
        Capture capture = requireCapture(id);
        synchronized (capture) {
            if (capture.finished || capture.pause == null || capture.pause.sequence() != checkpointSequence) {
                throw new ConflictException("This pause is no longer active; refresh the execution state");
            }
            if (command == Command.CONTINUE) {
                capture.runToEnd = true;
            }
            if (command == Command.CANCEL) {
                capture.cancelled = true;
            }
            capture.pause = null;
            capture.notifyAll();
        }
    }

    public void enter(String className, String method) {
        Capture capture = current.get();
        capture.stack.push(new Frame(className, method));
        String layer = className.substring("dev.chainguard.".length()).split("\\.")[0];
        String explanation = switch (layer) {
            case "controller" -> "El controlador atiende la petición HTTP.";
            case "repository" -> "El repositorio prepara el acceso a PostgreSQL.";
            default -> "El servicio ejecuta esta operación del backend.";
        };
        String operation = className.substring(className.lastIndexOf('.') + 1) + "." + method;
        explanation = switch (operation) {
            case "BlockchainService.create" -> "Coordina la creación y firma de un bloque dentro de una transacción.";
            case "BlockchainService.verifyChain" -> "Solicita los bloques guardados y verifica la cadena completa.";
            case "BlockRepository.lockChain" -> "Solicita el bloqueo de la cadena para evitar creaciones simultáneas inconsistentes.";
            case "BlockRepository.insert" -> "Solicita insertar el bloque; aún falta confirmar la transacción.";
            case "ChainValidationService.validate" -> "Comprueba los hashes, enlaces y firmas de los bloques recibidos.";
            case "CanonicalBlockEncoder.encode" -> "Convierte los campos del bloque en bytes con una codificación determinista.";
            case "Sha256Service.hash" -> "Calcula la huella SHA-256 de los bytes recibidos usando Bouncy Castle.";
            case "Ed25519Service.sign" -> "Firma el hash con Ed25519 y la clave privada externa.";
            case "Ed25519Service.verify" -> "Comprueba la firma Ed25519 con la clave pública.";
            case "TraceRepository.save" -> "Guarda las trazas criptográficas de esta operación en PostgreSQL.";
            default -> explanation;
        };
        event("METHOD_ENTER", explanation, null, null, null);
    }

    public void leave(long elapsed, boolean success) {
        event(success ? "METHOD_EXIT" : "METHOD_ERROR",
                success ? "El método terminó correctamente." : "El método terminó con un error.",
                null, elapsed, success);
        current.get().stack.pop();
    }

    public void event(String type, String text, String sql, Long duration, Boolean success) {
        Capture capture = current.get();
        if (capture == null) {
            return;
        }
        synchronized (capture) {
            int sequence = capture.nextSequence++;
            if (capture.events.size() >= MAX_EVENTS) {
                capture.droppedEvents++;
                if (!isControlEvent(type)) {
                    return;
                }
                // Keep pauses, transaction outcome and HTTP completion even when detail is full.
                int replace = capture.events.size() - 1;
                while (replace >= 0 && isControlEvent(capture.events.get(replace).type())) {
                    replace--;
                }
                capture.events.remove(Math.max(0, replace));
            }
            Frame frame = capture.stack.peek();
            capture.events.add(new ExecutionEvent(
                    sequence, Instant.now(), type,
                    frame == null ? null : frame.className(),
                    frame == null ? null : frame.method(),
                    capture.stack.size(), text, sql, duration, success));
        }
    }

    private static boolean isControlEvent(String type) {
        return switch (type) {
            case "HTTP_START", "HTTP_END", "STEP_READY", "TRANSACTION_COMMIT",
                    "TRANSACTION_ROLLBACK", "TRANSACTION_UNKNOWN" -> true;
            default -> false;
        };
    }

    public void finish(int httpStatus) {
        Capture capture = current.get();
        try {
            event("HTTP_END", "Spring Boot terminó la solicitud con estado HTTP " + httpStatus + ".",
                    null, System.nanoTime() - capture.startedNanos, httpStatus < 400);
            synchronized (capture) {
                capture.httpStatus = httpStatus;
                capture.finishedAt = Instant.now();
                capture.finished = true;
            }
        } finally {
            current.remove();
        }
    }

    public Snapshot get(UUID id) {
        Capture capture = requireCapture(id);
        synchronized (capture) {
            return new Snapshot(capture.id, capture.request, capture.startedAt, capture.finished,
                    capture.httpStatus, capture.droppedEvents, List.copyOf(capture.events),
                    capture.stepMode, capture.pause, capture.stageCount, capture.cancelled, capture.pausedNanos,
                    capture.traceId);
        }
    }

    private synchronized Capture requireCapture(UUID id) {
        Capture capture = captures.get(id);
        if (capture == null || (capture.finished && capture.finishedAt.isBefore(Instant.now().minus(RETENTION)))) {
            throw new NotFoundException("Debug capture not found or expired");
        }
        return capture;
    }

    public record Snapshot(UUID id, String request, Instant startedAt, boolean finished,
                           Integer httpStatus, int droppedEvents, List<ExecutionEvent> events,
                           boolean stepMode, PausePoint pause, int stageCount, boolean cancelled, long pausedNanos,
                           String traceId) {}

    public record PausePoint(int sequence, int number, String phase, String title, String description,
                             Instant deadline, boolean transactionActive) {}

    public enum Command {
        NEXT,
        CONTINUE,
        CANCEL
    }

    private record Frame(String className, String method) {}

    private static class Capture {
        private final UUID id;
        private final String request;
        private final Instant startedAt = Instant.now();
        private final long startedNanos = System.nanoTime();
        private final List<ExecutionEvent> events = new ArrayList<>();
        private final Deque<Frame> stack = new ArrayDeque<>();
        private volatile boolean finished;
        private Instant finishedAt;
        private Integer httpStatus;
        private int droppedEvents;
        private int nextSequence;
        private final boolean stepMode;
        private boolean runToEnd;
        private boolean cancelled;
        private boolean timedOut;
        private int stageCount;
        private long pausedNanos;
        private PausePoint pause;
        private final String traceId;

        private Capture(UUID id, String request, boolean stepMode) {
            this.id = id;
            this.request = request;
            this.stepMode = stepMode;
            io.opentelemetry.api.trace.SpanContext context = Span.current().getSpanContext();
            this.traceId = context.isValid() ? context.getTraceId() : null;
        }
    }
}
