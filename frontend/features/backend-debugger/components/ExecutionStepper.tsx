import { Play, SkipForward, Square } from "lucide-react";
import { Button } from "@/shared/ui/button";
import type { Capture, ExecutionCommand } from "../types";

interface ExecutionStepperProps {
    capture: Capture;
    canControl: boolean;
    commanding: boolean;
    onCommand: (command: ExecutionCommand) => void;
}

export function ExecutionStepper({
    capture,
    canControl,
    commanding,
    onCommand,
}: ExecutionStepperProps) {
    const pause = capture.pause;
    return (
        <section
            className="space-y-3 rounded-lg border bg-muted/20 p-3"
            aria-label="Depuración por etapas"
        >
            <div aria-live="polite" className="space-y-1">
                <p className="text-sm font-medium">
                    {pause ? `Etapa ${pause.number} · ${pause.title}` : "Ejecutando la etapa…"}
                </p>
                <p className="text-sm leading-relaxed text-muted-foreground">
                    {pause
                        ? "El backend está detenido antes de esta etapa."
                        : "Esperando la siguiente pausa del backend."}
                </p>
                {pause?.transactionActive && (
                    <p className="text-xs text-muted-foreground">
                        Transacción abierta, todavía sin confirmar.
                    </p>
                )}
                {pause && (
                    <p className="text-xs text-muted-foreground">
                        Espera hasta{" "}
                        {new Date(pause.deadline).toLocaleTimeString("es-MX", { hour12: false })}.
                    </p>
                )}
            </div>
            <Button className="w-full" disabled={!canControl} onClick={() => onCommand("NEXT")}>
                <Play />{" "}
                {commanding
                    ? "Enviando…"
                    : pause?.phase === "COMMIT_TRANSACTION"
                      ? "Confirmar y terminar"
                      : "Siguiente"}
            </Button>
            <div className="grid grid-cols-2 gap-2">
                <Button
                    variant="outline"
                    size="sm"
                    disabled={!canControl}
                    onClick={() => onCommand("CONTINUE")}
                >
                    <SkipForward /> Continuar todo
                </Button>
                <Button
                    variant="outline"
                    size="sm"
                    disabled={!canControl}
                    onClick={() => onCommand("CANCEL")}
                >
                    <Square /> Cancelar
                </Button>
            </div>
        </section>
    );
}
