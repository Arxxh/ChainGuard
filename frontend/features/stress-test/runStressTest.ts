import type { ValidationReport } from "../blockchain/types";
import type { StressClient, StressSnapshot, VerificationCounts } from "./types";

export const MAX_STRESS_BLOCKS = 100;
export const STRESS_CONCURRENCY = 4;

export function verificationCounts(report: ValidationReport | null): VerificationCounts {
    if (!report) {
        return { blocks: 0, validHashes: 0, validSignatures: 0, complete: false };
    }
    let validHashes = 0;
    let validSignatures = 0;
    for (const block of report.blocks) {
        if (block.checks?.some((check) => check.type === "VERIFY_HASH" && check.success)) {
            validHashes += 1;
        }
        if (block.checks?.some((check) => check.type === "VERIFY_SIGNATURE" && check.success)) {
            validSignatures += 1;
        }
    }
    const blocks = report.blocks.length;
    return {
        blocks,
        validHashes,
        validSignatures,
        complete:
            report.valid && blocks > 0 && validHashes === blocks && validSignatures === blocks,
    };
}

interface StressOptions {
    count: number;
    runId: string;
    client: StressClient;
    signal: AbortSignal;
    onProgress: (snapshot: StressSnapshot) => void;
}

/** Stop scheduling on cancellation/error; await in-flight writes before final verification. */
export async function runStressTest({
    count,
    runId,
    client,
    signal,
    onProgress,
}: StressOptions): Promise<StressSnapshot> {
    if (!Number.isInteger(count) || count < 1 || count > MAX_STRESS_BLOCKS) {
        throw new Error(`Elige entre 1 y ${MAX_STRESS_BLOCKS} bloques.`);
    }
    const startedAt = performance.now();
    let next = 0;
    let writeFailed = false;
    let state: StressSnapshot = {
        runId,
        requested: count,
        created: 0,
        failed: 0,
        phase: "creating",
        elapsedMs: 0,
        error: "",
        traceId: null,
        report: null,
    };

    function publish(changes: Partial<StressSnapshot> = {}) {
        state = { ...state, ...changes, elapsedMs: performance.now() - startedAt };
        onProgress(state);
    }

    async function worker() {
        while (!signal.aborted && !writeFailed && next < count) {
            const ordinal = ++next;
            try {
                await client.createBlock(
                    `Prueba de estrés ${runId} · registro ${ordinal}/${count}`,
                );
                publish({ created: state.created + 1 });
            } catch (error) {
                writeFailed = true;
                publish({
                    failed: state.failed + 1,
                    error:
                        error instanceof Error ? error.message : "Falló una solicitud de creación.",
                });
            }
        }
    }

    publish();
    await Promise.all(Array.from({ length: Math.min(count, STRESS_CONCURRENCY) }, () => worker()));
    publish({ phase: "verifying" });
    try {
        const result = await client.verifyChain();
        const checks = verificationCounts(result.body);
        let phase: StressSnapshot["phase"] = "completed";
        if (writeFailed || !checks.complete) {
            phase = "failed";
        } else if (state.created < count) {
            phase = "stopped";
        }
        publish({
            phase,
            report: result.body,
            traceId: result.traceId,
            error:
                state.error ||
                (checks.complete ? "" : "La cadena no superó todas las verificaciones."),
        });
    } catch (error) {
        publish({
            phase: "failed",
            error: [
                state.error,
                error instanceof Error ? error.message : "No se pudo verificar la cadena.",
            ]
                .filter(Boolean)
                .join(" "),
        });
    }
    return state;
}
