import { useEffect, useRef, useState } from "react";
import { stressClient } from "./api";
import { runStressTest } from "./runStressTest";
import type { StressSnapshot } from "./types";

export function useStressTest() {
    const [count, setCount] = useState("20");
    const [snapshot, setSnapshot] = useState<StressSnapshot | null>(null);
    const [busy, setBusy] = useState(false);
    const [stopping, setStopping] = useState(false);
    const mounted = useRef(true);
    const running = useRef(false);
    const controller = useRef<AbortController | null>(null);

    useEffect(() => {
        mounted.current = true;
        return () => {
            mounted.current = false;
            controller.current?.abort();
        };
    }, []);

    async function run(token: string): Promise<StressSnapshot | undefined> {
        if (running.current || !token.trim()) {
            return;
        }
        running.current = true;
        controller.current = new AbortController();
        const initial: StressSnapshot = {
            runId: crypto.randomUUID(),
            requested: Number(count),
            created: 0,
            failed: 0,
            phase: "creating",
            elapsedMs: 0,
            error: "",
            traceId: null,
            report: null,
        };
        setBusy(true);
        setStopping(false);
        setSnapshot(initial);
        try {
            const result = await runStressTest({
                count: Number(count),
                runId: initial.runId,
                client: stressClient(token),
                signal: controller.current.signal,
                onProgress: (value) => {
                    if (mounted.current) {
                        setSnapshot(value);
                    }
                },
            });
            return mounted.current ? result : undefined;
        } catch (error) {
            if (mounted.current) {
                setSnapshot({
                    ...initial,
                    phase: "failed",
                    error: error instanceof Error ? error.message : "La prueba falló.",
                });
            }
        } finally {
            running.current = false;
            controller.current = null;
            if (mounted.current) {
                setBusy(false);
                setStopping(false);
            }
        }
    }

    function stop() {
        controller.current?.abort();
        setStopping(true);
    }

    function clear() {
        setSnapshot(null);
    }

    return { count, setCount, snapshot, busy, stopping, run, stop, clear };
}
