import { requestJson } from "../../shared/api/http";
import type { Capture, ExecutionCommand, JavaSource } from "./types";

export async function readCapture(id: string, token: string): Promise<Capture | null> {
    const response = await fetch(`/api/debug/executions/${id}`, {
        headers: { Authorization: `Bearer ${token}` },
        cache: "no-store",
    });
    if (response.status === 404) {
        return null; // The business request may not have reached the server yet.
    }
    if (!response.ok) {
        throw new Error(`No se pudo leer la captura (HTTP ${response.status}).`);
    }
    return response.json();
}

export function readJavaSource(
    className: string,
    token: string,
    signal: AbortSignal,
): Promise<JavaSource> {
    return requestJson(`/api/debug/sources/${encodeURIComponent(className)}`, {
        headers: { Authorization: `Bearer ${token}` },
        signal,
    });
}

export function executeObserved<T>(
    path: string,
    method: "GET" | "POST",
    token: string,
    id: string,
    data?: string,
): Promise<T> {
    return requestJson(path, {
        method,
        headers: {
            Authorization: `Bearer ${token}`,
            "X-Debug-Id": id,
            "X-Debug-Mode": "step",
            "Content-Type": "application/json",
        },
        body: method === "POST" ? JSON.stringify({ data }) : undefined,
    });
}

export async function controlExecution(
    id: string,
    token: string,
    checkpointSequence: number,
    command: ExecutionCommand,
): Promise<void> {
    const response = await fetch(`/api/debug/executions/${id}/commands`, {
        method: "POST",
        headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
        body: JSON.stringify({ checkpointSequence, command }),
        cache: "no-store",
    });
    if (!response.ok) {
        const problem = await response.json();
        throw new Error(
            problem.detail ?? `No se pudo controlar la ejecución (HTTP ${response.status}).`,
        );
    }
}
