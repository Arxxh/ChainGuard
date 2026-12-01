import { Button } from "@/shared/ui/button";
import { useId, useState } from "react";
import type { ExecutionEvent } from "../types";

const eventNames: Record<string, string> = {
    HTTP_START: "Solicitud recibida",
    STEP_READY: "Etapa preparada",
    HTTP_END: "Respuesta HTTP",
    METHOD_ENTER: "Entrada al método",
    METHOD_EXIT: "Salida del método",
    METHOD_ERROR: "Error en el método",
    METHOD_RESULT: "Resultado del método",
    SQL_EXECUTED: "Consulta SQL ejecutada",
    TRANSACTION_ACTIVE: "Transacción activa",
    TRANSACTION_COMMIT: "COMMIT confirmado",
    TRANSACTION_ROLLBACK: "ROLLBACK confirmado",
    TRANSACTION_UNKNOWN: "Resultado sin confirmar",
};

interface EventTimelineProps {
    events: ExecutionEvent[];
    selectedEvent: ExecutionEvent | undefined;
    onSelect: (event: ExecutionEvent) => void;
    stepMode: boolean;
    currentPauseSequence?: number;
}

export function EventTimeline({
    events,
    selectedEvent,
    onSelect,
    stepMode,
    currentPauseSequence,
}: EventTimelineProps) {
    const [showTechnical, setShowTechnical] = useState(false);
    const listId = useId();
    const visibleEvents =
        stepMode && !showTechnical
            ? events.filter((event) =>
                  ["STEP_READY", "HTTP_END", "TRANSACTION_ROLLBACK"].includes(event.type),
              )
            : events;

    return (
        <div className="timeline" aria-label="Eventos capturados">
            {stepMode && events.length > 0 && (
                <div className="sticky top-0 z-10 bg-background pb-2">
                    <Button
                        variant="outline"
                        size="sm"
                        className="w-full text-xs"
                        aria-expanded={showTechnical}
                        aria-controls={listId}
                        onClick={() => setShowTechnical((value) => !value)}
                    >
                        {showTechnical
                            ? "Mostrar solo etapas"
                            : `Detalle técnico (${events.length} eventos)`}
                    </Button>
                </div>
            )}
            {events.length === 0 && (
                <div className="empty-state">
                    <strong>Tu próxima operación avanzará por etapas</strong>
                    <p>Inicia una operación y pulsa Siguiente en cada pausa del backend.</p>
                </div>
            )}
            <div id={listId}>
                {visibleEvents.map((event, index) => (
                    <Button
                        variant="ghost"
                        key={event.sequence}
                        className={`event ${selectedEvent?.sequence === event.sequence ? "selected" : ""} ${event.success === false ? "failed" : ""}`}
                        onClick={() => onSelect(event)}
                        aria-pressed={selectedEvent?.sequence === event.sequence}
                    >
                        <span className="event-meta">
                            {stepMode && !showTechnical && event.type === "STEP_READY"
                                ? `Etapa ${index + 1} · ${event.sequence === currentPauseSequence ? "En pausa" : "Punto alcanzado"}`
                                : `#${event.sequence + 1} · ${eventNames[event.type] ?? event.type}`}
                        </span>
                        <strong style={{ paddingLeft: Math.min(event.depth, 5) * 6 }}>
                            {event.type === "STEP_READY" && !showTechnical
                                ? event.text.split(". ")[0]
                                : event.method
                                  ? `${event.className?.split(".").at(-1)}.${event.method}()`
                                  : eventNames[event.type]}
                        </strong>
                        <span className="event-time">
                            {new Date(event.timestamp).toLocaleTimeString("es-MX", {
                                hour12: false,
                            })}
                            {event.durationNanos !== null &&
                                ` · ${(event.durationNanos / 1e6).toFixed(3)} ms`}
                        </span>
                    </Button>
                ))}
            </div>
        </div>
    );
}
