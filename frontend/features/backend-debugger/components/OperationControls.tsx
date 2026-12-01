import { useId, type ReactNode } from "react";
import { Database, Play, ShieldCheck } from "lucide-react";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/shared/ui/card";
import { Field, FieldDescription, FieldGroup, FieldLabel, FieldSet } from "@/shared/ui/field";
import { Input } from "@/shared/ui/input";
import { Separator } from "@/shared/ui/separator";
import { Textarea } from "@/shared/ui/textarea";
import { ErrorAlert } from "@/shared/ui/ErrorAlert";
import type { Capture, DebugOperation, ExecutionCommand } from "../types";
import { ExecutionStepper } from "./ExecutionStepper";

interface OperationControlsProps {
    token: string;
    data: string;
    busy: boolean;
    capture: Capture | null;
    notice: string;
    error: string;
    commanding: boolean;
    canControl: boolean;
    onTokenChange: (value: string) => void;
    onDataChange: (value: string) => void;
    onRun: (operation: DebugOperation) => void;
    onCommand: (command: ExecutionCommand) => void;
    children?: ReactNode;
}

export function OperationControls({
    token,
    data,
    busy,
    capture,
    notice,
    error,
    commanding,
    canControl,
    onTokenChange,
    onDataChange,
    onRun,
    onCommand,
    children,
}: OperationControlsProps) {
    const tokenId = useId();
    const dataId = useId();
    const sqlCount = capture?.events.filter((event) => event.type === "SQL_EXECUTED").length ?? 0;
    const captureStatus = capture?.pause
        ? "Backend en pausa"
        : busy
          ? "Ejecutando"
          : capture?.cancelled
            ? "Cancelada"
            : capture?.finished
              ? "Captura terminada"
              : "En espera";

    return (
        <Card
            className="controls-panel gap-0 py-0"
            role="complementary"
            aria-label="Controles de ejecución"
        >
            <CardHeader className="p-5">
                <CardDescription className="text-xs tracking-wider">
                    CONTROL DE OPERACIONES
                </CardDescription>
                <CardTitle>
                    <h2 className="text-base">Observa el backend</h2>
                </CardTitle>
                <CardDescription className="leading-relaxed">
                    Avanza por etapas reales o ejecuta una prueba automática de creación y
                    verificación.
                </CardDescription>
            </CardHeader>
            <CardContent className="space-y-5 px-5 pb-5">
                {capture?.stepMode && !capture.finished && (
                    <div className="sticky top-0 z-10 -mx-5 bg-card px-5 py-3">
                        <ExecutionStepper
                            capture={capture}
                            canControl={canControl}
                            commanding={commanding}
                            onCommand={onCommand}
                        />
                    </div>
                )}
                <FieldSet disabled={busy}>
                    <FieldGroup className="gap-5">
                        <Field>
                            <FieldLabel htmlFor={tokenId}>Token local de acceso</FieldLabel>
                            <Input
                                id={tokenId}
                                type="password"
                                autoComplete="off"
                                spellCheck={false}
                                value={token}
                                onChange={(event) => onTokenChange(event.target.value)}
                                placeholder="Token del archivo write-token"
                                aria-describedby={`${tokenId}-help`}
                            />
                            <FieldDescription id={`${tokenId}-help`}>
                                Solo se mantiene en memoria durante esta sesión.
                            </FieldDescription>
                        </Field>
                        <Field>
                            <FieldLabel htmlFor={dataId}>Datos del nuevo bloque</FieldLabel>
                            <Textarea
                                id={dataId}
                                rows={4}
                                maxLength={8000}
                                value={data}
                                onChange={(event) => onDataChange(event.target.value)}
                                placeholder="Ej. Transferencia de $100"
                                aria-describedby={`${dataId}-help`}
                            />
                            <FieldDescription id={`${dataId}-help`}>
                                Crear guarda un bloque real en PostgreSQL.
                            </FieldDescription>
                        </Field>
                    </FieldGroup>
                </FieldSet>
                <div className="grid gap-2.5">
                    <Button
                        className="w-full"
                        disabled={busy || !data.trim() || !token.trim()}
                        onClick={() => onRun("create")}
                    >
                        <Play /> Crear bloque paso a paso
                    </Button>
                    <Button
                        variant="outline"
                        className="w-full"
                        disabled={busy || !token.trim()}
                        onClick={() => onRun("verify")}
                    >
                        <ShieldCheck /> Verificar cadena
                    </Button>
                    <Button
                        variant="outline"
                        className="w-full"
                        disabled={busy || !token.trim()}
                        onClick={() => onRun("read")}
                    >
                        <Database /> Leer bloques
                    </Button>
                </div>
                <Separator />
                {children}
                <Separator />
                <div className="space-y-3" aria-live="polite">
                    <Badge variant={busy ? "default" : "secondary"}>{captureStatus}</Badge>
                    <p className="text-sm leading-relaxed text-muted-foreground">{notice}</p>
                    {capture && (
                        <>
                            <code className="block break-all text-xs text-muted-foreground">
                                {capture.request}
                            </code>
                            <p className="text-sm text-muted-foreground">
                                {capture.stepMode
                                    ? `${capture.stageCount} etapas alcanzadas`
                                    : `${capture.events.length} eventos`}{" "}
                                · {sqlCount} sentencias SQL
                            </p>
                        </>
                    )}
                </div>
                <p className="text-sm leading-relaxed text-muted-foreground">
                    Una creación completa tiene siete etapas. Las llamadas internas se agrupan en el
                    detalle técnico.
                </p>
                {error && <ErrorAlert message={error} />}
            </CardContent>
        </Card>
    );
}
