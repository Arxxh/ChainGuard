export interface ExecutionEvent {
    sequence: number;
    timestamp: string;
    type: string;
    className: string | null;
    method: string | null;
    depth: number;
    text: string;
    sql: string | null;
    durationNanos: number | null;
    success: boolean | null;
}

export interface Capture {
    id: string;
    request: string;
    finished: boolean;
    httpStatus: number | null;
    droppedEvents: number;
    events: ExecutionEvent[];
    stepMode: boolean;
    pause: PausePoint | null;
    stageCount: number;
    cancelled: boolean;
    pausedNanos: number;
    traceId: string | null;
}

export interface PausePoint {
    sequence: number;
    number: number;
    phase: string;
    title: string;
    description: string;
    deadline: string;
    transactionActive: boolean;
}

export type ExecutionCommand = "NEXT" | "CONTINUE" | "CANCEL";

export interface JavaSource {
    className: string;
    code: string;
}

export type InspectorTab = "source" | "sql" | "block";
export type DebugOperation = "create" | "verify" | "read";
