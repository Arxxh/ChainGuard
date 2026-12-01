import { Activity, ChartNoAxesCombined } from "lucide-react";
import { Button } from "@/shared/ui/button";

interface TelemetryLinksProps {
    jaegerUrl: string;
    prometheusUrl: string;
    traceId?: string | null;
    finished?: boolean;
}

export function TelemetryLinks({
    jaegerUrl,
    prometheusUrl,
    traceId,
    finished,
}: TelemetryLinksProps) {
    const traceUrl =
        traceId && finished
            ? `${jaegerUrl.replace(/\/$/, "")}/trace/${encodeURIComponent(traceId)}`
            : jaegerUrl;
    const metricsUrl = new URL("/query", prometheusUrl);
    metricsUrl.searchParams.set(
        "g0.expr",
        'sum(jvm_memory_used_bytes{service_name="chainguard-backend",process_pid="1"}) / 1024 / 1024',
    );
    metricsUrl.searchParams.set("g0.tab", "0");

    return (
        <div
            className="flex flex-wrap items-center gap-2"
            aria-label="Herramientas de telemetría del backend"
        >
            <Button asChild variant="outline" size="sm">
                <a href={traceUrl} target="_blank" rel="noreferrer">
                    <Activity />{" "}
                    {traceId && finished ? "Ver esta traza en Jaeger" : "Trazas · Jaeger"}
                </a>
            </Button>
            <Button asChild variant="outline" size="sm">
                <a href={metricsUrl.toString()} target="_blank" rel="noreferrer">
                    <ChartNoAxesCombined /> Métricas · Prometheus
                </a>
            </Button>
        </div>
    );
}
