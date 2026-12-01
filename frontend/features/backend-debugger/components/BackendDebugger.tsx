"use client";

import { useEffect, useRef, useState } from "react";
import { Activity, Terminal } from "lucide-react";
import { Panel } from "../../../shared/ui/Panel";
import { Badge } from "@/shared/ui/badge";
import { Alert, AlertDescription, AlertTitle } from "@/shared/ui/alert";
import { ChainGraph, useBlockchain } from "../../blockchain";
import type { Block, CreatedBlock, ValidationReport } from "../../blockchain";
import { useExecutionCapture } from "../hooks/useExecutionCapture";
import type { DebugOperation, ExecutionEvent, InspectorTab } from "../types";
import { EventTimeline } from "./EventTimeline";
import { ExecutionInspector } from "./ExecutionInspector";
import { OperationControls } from "./OperationControls";
import { TelemetryLinks } from "./TelemetryLinks";
import { StressTestControls, StressTestResults, useStressTest } from "../../stress-test";
import { LabResetControls, resetLab } from "../../lab-reset";

interface BackendDebuggerProps {
    jaegerUrl: string;
    prometheusUrl: string;
}

/** Coordinates features; rendering and network details live in focused components/hooks. */
export function BackendDebugger({ jaegerUrl, prometheusUrl }: BackendDebuggerProps) {
    const [token, setToken] = useState("");
    const [data, setData] = useState("");
    const [selectedBlock, setSelectedBlock] = useState(0);
    const [selectedSequence, setSelectedSequence] = useState<number | null>(null);
    const [report, setReport] = useState<ValidationReport | null>(null);
    const [tab, setTab] = useState<InspectorTab>("source");
    const chain = useBlockchain();
    const execution = useExecutionCapture();
    const stress = useStressTest();
    const [lastOperation, setLastOperation] = useState<"debug" | "stress">("debug");
    const operationRunning = useRef(false);
    const [resetting, setResetting] = useState(false);
    const [resetError, setResetError] = useState("");
    const [resetTraceId, setResetTraceId] = useState<string | null>(null);
    const [graphVersion, setGraphVersion] = useState(0);
    const busy = execution.busy || stress.busy || resetting;
    const events = execution.capture?.events ?? [];
    const pauseSequence = execution.capture?.pause?.sequence;

    useEffect(() => {
        if (pauseSequence !== undefined) {
            setSelectedSequence(pauseSequence);
            setTab("source");
        }
    }, [pauseSequence]);
    const selectedEvent =
        events.find((event) => event.sequence === selectedSequence) ??
        events.findLast((event) => event.className !== null) ??
        events.at(-1);

    function selectEvent(event: ExecutionEvent) {
        setSelectedSequence(event.sequence);
        setTab("source");
    }

    async function run(operation: DebugOperation) {
        if (operationRunning.current) {
            return;
        }
        operationRunning.current = true;
        setLastOperation("debug");
        setResetError("");
        setResetTraceId(null);
        try {
            setSelectedSequence(null);
            setReport(null);
            setTab("source");
            if (operation === "create") {
                const result = await execution.run<CreatedBlock>(
                    "/api/blocks",
                    "POST",
                    token,
                    data,
                );
                if (result) {
                    setSelectedBlock(result.block.index);
                    setData("");
                }
            } else if (operation === "verify") {
                const result = await execution.run<ValidationReport>(
                    "/api/chain/verify",
                    "GET",
                    token,
                );
                if (result) {
                    setReport(result);
                }
            } else {
                await execution.run<Block[]>("/api/blocks?from=0&limit=100", "GET", token);
            }
            await chain.refresh();
        } finally {
            operationRunning.current = false;
        }
    }

    async function runStress() {
        if (operationRunning.current) {
            return;
        }
        operationRunning.current = true;
        setLastOperation("stress");
        setResetError("");
        setResetTraceId(null);
        setReport(null);
        try {
            const result = await stress.run(token);
            if (result) {
                setReport(result.report);
                await chain.refresh();
            }
        } finally {
            operationRunning.current = false;
        }
    }

    async function reset() {
        if (operationRunning.current || !token.trim()) {
            return;
        }
        operationRunning.current = true;
        setResetting(true);
        setResetError("");
        setResetTraceId(null);
        setLastOperation("debug");
        execution.clear("Reiniciando el historial del laboratorio…");
        stress.clear();
        setReport(null);
        setSelectedSequence(null);
        setSelectedBlock(0);
        setTab("block");
        try {
            const result = await resetLab(token);
            execution.clear(
                `Historial reiniciado: ${result.body.deletedBlocks} bloques eliminados. Génesis listo; el siguiente bloque tendrá índice 1.`,
            );
            stress.clear();
            setLastOperation("debug");
            setResetTraceId(result.traceId);
            setReport(null);
            setSelectedSequence(null);
            setSelectedBlock(0);
            setTab("block");
        } catch (error) {
            execution.clear(
                "No se pudo confirmar el reinicio. Se ha vuelto a consultar la cadena guardada.",
            );
            setResetError(
                error instanceof Error ? error.message : "No se pudo reiniciar el laboratorio.",
            );
        } finally {
            await chain.refresh();
            setGraphVersion((value) => value + 1);
            setResetting(false);
            operationRunning.current = false;
        }
    }

    return (
        <main className="dashboard">
            <header className="page-header">
                <div>
                    <p className="project-name">
                        chainguard <span>/ laboratorio local</span>
                    </p>
                    <h1>Inspector del backend</h1>
                </div>
                <div className="flex flex-wrap items-center gap-3">
                    <TelemetryLinks
                        jaegerUrl={jaegerUrl}
                        prometheusUrl={prometheusUrl}
                        traceId={
                            lastOperation === "stress"
                                ? stress.snapshot?.traceId
                                : (execution.capture?.traceId ?? resetTraceId)
                        }
                        finished={
                            lastOperation === "stress"
                                ? !stress.busy
                                : (execution.capture?.finished ?? !!resetTraceId)
                        }
                    />
                    <Badge
                        variant="outline"
                        className="gap-2 px-3 py-1.5 font-mono text-xs text-muted-foreground"
                    >
                        <Terminal size={15} /> LOCAL / SPRING BOOT
                    </Badge>
                </div>
            </header>
            <OperationControls
                token={token}
                data={data}
                busy={busy}
                capture={lastOperation === "debug" ? execution.capture : null}
                notice={
                    lastOperation === "stress"
                        ? "El resumen de creación, hashes y firmas aparece en el panel de resultados."
                        : execution.notice
                }
                error={resetError || execution.error || chain.error}
                commanding={execution.commanding}
                canControl={execution.canControl}
                onTokenChange={setToken}
                onDataChange={setData}
                onRun={(operation) => void run(operation)}
                onCommand={(command) => void execution.control(command, token)}
            >
                <StressTestControls
                    count={stress.count}
                    tokenPresent={!!token.trim()}
                    disabled={execution.busy || resetting}
                    busy={stress.busy}
                    stopping={stress.stopping}
                    snapshot={stress.snapshot}
                    onCountChange={stress.setCount}
                    onRun={() => void runStress()}
                    onStop={stress.stop}
                />
                <LabResetControls
                    disabled={execution.busy || stress.busy || !token.trim()}
                    busy={resetting}
                    onReset={() => void reset()}
                />
            </OperationControls>
            <ChainGraph
                viewKey={graphVersion}
                blocks={chain.blocks}
                selectedIndex={selectedBlock}
                report={report}
                hasMore={chain.hasMore}
                busy={busy}
                onSelect={(index) => {
                    setSelectedBlock(index);
                    setTab("block");
                    if (!stress.busy) {
                        setLastOperation("debug");
                    }
                }}
                onLoadMore={() => void chain.loadMore()}
            />
            {lastOperation === "stress" ? (
                <StressTestResults snapshot={stress.snapshot} jaegerUrl={jaegerUrl} />
            ) : (
                <Panel
                    title="Ejecución real"
                    eyebrow="SOLICITUD OBSERVADA"
                    icon={Activity}
                    className="execution-panel"
                    action={
                        execution.capture && (
                            <code className="capture-id" title={execution.capture.id}>
                                {execution.capture.id.slice(0, 8)}
                            </code>
                        )
                    }
                >
                    <div className="execution-workspace">
                        <EventTimeline
                            events={events}
                            stepMode={execution.capture?.stepMode ?? true}
                            currentPauseSequence={pauseSequence}
                            selectedEvent={selectedEvent}
                            onSelect={selectEvent}
                        />
                        <ExecutionInspector
                            events={events}
                            selectedEvent={selectedEvent}
                            token={token}
                            block={chain.blocks.find((block) => block.index === selectedBlock)}
                            selectedBlock={selectedBlock}
                            pausedSequence={pauseSequence}
                            tab={tab}
                            onTabChange={setTab}
                            onEventSelect={selectEvent}
                        />
                    </div>
                    {!!execution.capture?.droppedEvents && (
                        <Alert className="m-4 w-auto" role="status">
                            <AlertTitle>Detalle técnico resumido</AlertTitle>
                            <AlertDescription>
                                Se omitieron {execution.capture.droppedEvents} eventos del inspector
                                por su límite de memoria. Las etapas y el resultado HTTP se conservan.
                                Este aviso no indica un fallo de hashes o firmas; consulta el
                                resultado de verificación de la cadena.
                            </AlertDescription>
                        </Alert>
                    )}
                    <p className="footnote">
                        Pausas reales antes de cada etapa. La línea marcada identifica su método; no
                        es depuración por instrucción JVM. El detalle técnico conserva las llamadas
                        internas. Los tiempos de métodos excluyen la espera manual; el total HTTP la
                        incluye.
                    </p>
                    {execution.capture?.traceId && (
                        <p className="px-5 pb-4 text-xs text-muted-foreground">
                            OpenTelemetry traceId:{" "}
                            <code className="break-all">{execution.capture.traceId}</code>. La traza
                            completa se consulta en Jaeger al terminar; puede tardar unos segundos
                            en exportarse.
                        </p>
                    )}
                </Panel>
            )}
        </main>
    );
}
