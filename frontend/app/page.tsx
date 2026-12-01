import { BackendDebugger } from "../features/backend-debugger";

export const dynamic = "force-dynamic";

export default function Page() {
    return (
        <BackendDebugger
            jaegerUrl={process.env.JAEGER_PUBLIC_URL ?? "http://localhost:16686"}
            prometheusUrl={process.env.PROMETHEUS_PUBLIC_URL ?? "http://localhost:19090"}
        />
    );
}
