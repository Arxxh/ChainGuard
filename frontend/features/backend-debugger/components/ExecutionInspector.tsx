import { Button } from "@/shared/ui/button";
import { Badge } from "@/shared/ui/badge";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/shared/ui/tabs";
import { ErrorAlert } from "@/shared/ui/ErrorAlert";
import { Braces, Code2, Database } from "lucide-react";
import { CodeViewer } from "../../../shared/ui/CodeViewer";
import type { Block } from "../../blockchain";
import { useJavaSource } from "../hooks/useJavaSource";
import type { ExecutionEvent, InspectorTab } from "../types";

interface ExecutionInspectorProps {
    events: ExecutionEvent[];
    selectedEvent: ExecutionEvent | undefined;
    token: string;
    block: Block | undefined;
    selectedBlock: number;
    pausedSequence?: number;
    tab: InspectorTab;
    onTabChange: (tab: InspectorTab) => void;
    onEventSelect: (event: ExecutionEvent) => void;
}

function methodDeclaration(code: string, method: string | null): number {
    if (!method) {
        return -1;
    }
    const declaration = new RegExp(`public[\\s\\w<>,.?\\[\\]]+\\b${method}\\s*\\(`);
    const match = declaration.exec(code);
    return match ? code.slice(0, match.index).split("\n").length - 1 : -1;
}

export function ExecutionInspector({
    events,
    selectedEvent,
    token,
    block,
    selectedBlock,
    pausedSequence,
    tab,
    onTabChange,
    onEventSelect,
}: ExecutionInspectorProps) {
    const { source, error } = useJavaSource(selectedEvent?.className, token);
    const queries = events.filter((event) => event.type === "SQL_EXECUTED");
    const hasMatchingSource = source && source.className === selectedEvent?.className;
    const focusedLine = hasMatchingSource
        ? methodDeclaration(source.code, selectedEvent?.method ?? null)
        : -1;

    return (
        <Tabs
            className="inspector gap-0"
            value={tab}
            onValueChange={(value) => {
                if (value === "source" || value === "sql" || value === "block") {
                    onTabChange(value);
                }
            }}
        >
            <div className="inspector-tabs">
                <TabsList aria-label="Inspector" className="w-full">
                    <TabsTrigger value="source">
                        <Code2 size={16} /> Código Java
                    </TabsTrigger>
                    <TabsTrigger value="sql">
                        <Database size={16} /> SQL{" "}
                        <Badge variant="secondary" className="px-1.5 py-0 text-xs">
                            {queries.length}
                        </Badge>
                    </TabsTrigger>
                    <TabsTrigger value="block">
                        <Braces size={16} /> Bloque #{selectedBlock}
                    </TabsTrigger>
                </TabsList>
            </div>

            <TabsContent value="source" className="min-w-0">
                <div className="explanation" aria-live="polite">
                    <span className="eyebrow">
                        {selectedEvent?.sequence === pausedSequence
                            ? "DETENIDO ANTES DE ESTA ETAPA"
                            : "PUNTO OBSERVADO"}
                    </span>
                    <p>
                        {selectedEvent?.text ??
                            "Selecciona un evento para ver qué hizo el backend."}
                    </p>
                    {selectedEvent?.sql && <pre className="sql">{selectedEvent.sql}</pre>}
                </div>
                {error && <ErrorAlert message={error} className="m-4 w-auto" />}
                {hasMatchingSource ? (
                    <>
                        <div className="file-heading">
                            <code>{source.className.replaceAll(".", "/")}.java</code>
                            <small>Fuente del build · declaración del método</small>
                        </div>
                        <CodeViewer
                            code={source.code}
                            language="java"
                            focusedLine={focusedLine}
                            label="Código fuente real de Java"
                        />
                    </>
                ) : (
                    <div className="empty-state">
                        {selectedEvent?.className
                            ? "Cargando el archivo Java…"
                            : "Selecciona un evento de método o SQL para abrir su código Java."}
                    </div>
                )}
            </TabsContent>
            <TabsContent value="sql" className="min-w-0">
                <div className="explanation">
                    <span className="eyebrow">POSTGRESQL / JDBC</span>
                    <p>
                        Sentencias ejecutadas durante esta solicitud. Los valores de los parámetros
                        se omiten.
                    </p>
                </div>
                <div className="sql-list">
                    {queries.map((event) => (
                        <div className="sql-entry" key={event.sequence}>
                            <div className="sql-entry-heading">
                                <span>Evento #{event.sequence + 1}</span>
                                <span>
                                    {event.success ? "Ejecutada" : "Error"} ·{" "}
                                    {((event.durationNanos ?? 0) / 1e6).toFixed(3)} ms
                                </span>
                            </div>
                            <pre className="sql">{event.sql}</pre>
                            <Button
                                variant="outline"
                                size="sm"
                                onClick={() => onEventSelect(event)}
                            >
                                Ver método de origen
                            </Button>
                        </div>
                    ))}
                    {queries.length === 0 && (
                        <p className="empty-state">No se han capturado consultas SQL.</p>
                    )}
                </div>
            </TabsContent>
            <TabsContent value="block" className="min-w-0">
                <div className="explanation">
                    <span className="eyebrow">DATOS REALES DE POSTGRESQL</span>
                    <p>Datos, hashes SHA-256, firma Ed25519 e identificador de la clave pública.</p>
                </div>
                {block ? (
                    <CodeViewer
                        code={JSON.stringify(block, null, 4)}
                        language="json"
                        label="JSON del bloque"
                    />
                ) : (
                    <p className="empty-state">Selecciona un bloque en la cadena.</p>
                )}
            </TabsContent>
        </Tabs>
    );
}
