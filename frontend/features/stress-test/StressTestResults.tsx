import { Gauge } from "lucide-react";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Panel } from "@/shared/ui/Panel";
import { ErrorAlert } from "@/shared/ui/ErrorAlert";
import { verificationCounts } from "./runStressTest";
import type { StressSnapshot } from "./types";

const labels = {
    creating: "Creando bloques",
    verifying: "Verificando cadena",
    completed: "Prueba completada",
    stopped: "Prueba detenida",
    failed: "Prueba con incidencias",
};

export function StressTestResults({
    snapshot,
    jaegerUrl,
}: {
    snapshot: StressSnapshot | null;
    jaegerUrl: string;
}) {
    const counts = verificationCounts(snapshot?.report ?? null);
    const traceUrl = snapshot?.traceId
        ? `${jaegerUrl.replace(/\/$/, "")}/trace/${encodeURIComponent(snapshot.traceId)}`
        : null;
    return (
        <Panel
            title="Resultado de la prueba de estrés"
            eyebrow="SOLICITUDES AUTOMÁTICAS"
            icon={Gauge}
            className="execution-panel"
        >
            {snapshot && (
                <div className="space-y-5 p-5" aria-live="polite">
                    <Badge variant={snapshot.phase === "failed" ? "destructive" : "secondary"}>
                        {labels[snapshot.phase]}
                    </Badge>
                    <dl className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
                        {[
                            [
                                "Creaciones confirmadas",
                                `${snapshot.created} / ${snapshot.requested}`,
                            ],
                            ["Solicitudes fallidas", String(snapshot.failed)],
                            [
                                "Hashes válidos",
                                snapshot.report
                                    ? `${counts.validHashes} / ${counts.blocks}`
                                    : "Pendiente",
                            ],
                            [
                                "Firmas Ed25519 válidas",
                                snapshot.report
                                    ? `${counts.validSignatures} / ${counts.blocks}`
                                    : "Pendiente",
                            ],
                        ].map(([label, value]) => (
                            <div key={label} className="rounded-lg border p-4">
                                <dt className="text-sm text-muted-foreground">{label}</dt>
                                <dd className="mt-2 text-xl font-semibold tabular-nums">{value}</dd>
                            </div>
                        ))}
                    </dl>
                    {snapshot.report && (
                        <p className="text-sm">
                            {counts.complete
                                ? `La cadena completa es válida: ${counts.blocks} bloques verificados, incluido el génesis.`
                                : `La verificación no fue satisfactoria. Primer bloque inválido: ${snapshot.report.firstInvalidIndex ?? "consultar el reporte"}.`}
                        </p>
                    )}
                    <p className="text-sm text-muted-foreground">
                        Tiempo del lote: {(snapshot.elapsedMs / 1000).toFixed(2)} s, incluidas las
                        solicitudes HTTP y la verificación final. Los hashes y las firmas se
                        comprueban en Spring Boot.
                    </p>
                    {snapshot.error && <ErrorAlert message={snapshot.error} />}
                    {snapshot.failed > 0 && (
                        <p className="text-sm text-muted-foreground">
                            No se reintentan escrituras fallidas. Si hubo un error de conexión, una
                            solicitud puede haberse guardado sin que llegara su respuesta; consulta
                            la cadena antes de repetir la prueba.
                        </p>
                    )}
                    {traceUrl && (
                        <Button asChild variant="outline">
                            <a href={traceUrl} target="_blank" rel="noreferrer">
                                Ver verificación final en Jaeger
                            </a>
                        </Button>
                    )}
                    <p className="break-all font-mono text-xs text-muted-foreground">
                        Lote: {snapshot.runId}
                    </p>
                </div>
            )}
        </Panel>
    );
}
