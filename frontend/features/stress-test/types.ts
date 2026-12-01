import type { ValidationReport } from "../blockchain/types";

export type StressPhase = "creating" | "verifying" | "completed" | "stopped" | "failed";

export interface StressSnapshot {
    runId: string;
    requested: number;
    created: number;
    failed: number;
    phase: StressPhase;
    elapsedMs: number;
    error: string;
    traceId: string | null;
    report: ValidationReport | null;
}

export interface StressClient {
    createBlock: (data: string) => Promise<void>;
    verifyChain: () => Promise<{ body: ValidationReport; traceId: string | null }>;
}

export interface VerificationCounts {
    blocks: number;
    validHashes: number;
    validSignatures: number;
    complete: boolean;
}
