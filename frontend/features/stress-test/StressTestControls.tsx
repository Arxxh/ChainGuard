import { useId } from "react";
import { Gauge, Square } from "lucide-react";
import { Button } from "@/shared/ui/button";
import { Input } from "@/shared/ui/input";
import { Field, FieldDescription, FieldLabel } from "@/shared/ui/field";
import { MAX_STRESS_BLOCKS, STRESS_CONCURRENCY } from "./runStressTest";
import type { StressSnapshot } from "./types";

interface StressTestControlsProps {
    count: string;
    tokenPresent: boolean;
    disabled: boolean;
    busy: boolean;
    stopping: boolean;
    snapshot: StressSnapshot | null;
    onCountChange: (value: string) => void;
    onRun: () => void;
    onStop: () => void;
}

export function StressTestControls({
    count,
    tokenPresent,
    disabled,
    busy,
    stopping,
    snapshot,
    onCountChange,
    onRun,
    onStop,
}: StressTestControlsProps) {
    const id = useId();
    const numericCount = Number(count);
    const validCount =
        Number.isInteger(numericCount) && numericCount >= 1 && numericCount <= MAX_STRESS_BLOCKS;
    return (
        <section className="space-y-3" aria-label="Prueba de estrés automática">
            <h3 className="text-sm font-semibold">Prueba de estrés automática</h3>
            <Field>
                <FieldLabel htmlFor={id}>Cantidad de bloques</FieldLabel>
                <Input
                    id={id}
                    type="number"
                    min={1}
                    max={MAX_STRESS_BLOCKS}
                    step={1}
                    value={count}
                    disabled={disabled || busy}
                    aria-describedby={`${id}-help`}
                    onChange={(event) => onCountChange(event.target.value)}
                />
                <FieldDescription id={`${id}-help`}>
                    De 1 a {MAX_STRESS_BLOCKS}, hasta {STRESS_CONCURRENCY} solicitudes simultáneas.
                    Los bloques se guardan en PostgreSQL. Al finalizar se verifican hashes y firmas
                    de toda la cadena.
                </FieldDescription>
            </Field>
            <Button
                className="w-full"
                variant="outline"
                disabled={disabled || busy || !tokenPresent || !validCount}
                onClick={onRun}
            >
                <Gauge /> Ejecutar prueba de estrés
            </Button>
            {busy && (
                <div className="space-y-2" aria-live="polite">
                    <p className="text-sm text-muted-foreground">
                        {snapshot?.phase === "verifying"
                            ? "Verificando hashes y firmas…"
                            : `${snapshot?.created ?? 0} de ${snapshot?.requested ?? numericCount} creaciones confirmadas`}
                    </p>
                    <progress
                        className="h-2 w-full accent-foreground"
                        aria-label="Creaciones confirmadas"
                        value={snapshot?.created ?? 0}
                        max={numericCount}
                    />
                    <Button
                        className="w-full"
                        variant="outline"
                        disabled={stopping || snapshot?.phase === "verifying"}
                        onClick={onStop}
                    >
                        <Square />{" "}
                        {stopping ? "Terminando solicitudes en curso…" : "Detener prueba"}
                    </Button>
                    <p className="text-sm text-muted-foreground">
                        Detener conserva los bloques ya guardados y espera las solicitudes en curso
                        antes de verificar.
                    </p>
                </div>
            )}
        </section>
    );
}
