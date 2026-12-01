import { requestJsonWithTrace } from "@/shared/api/http";
import type { Block } from "../blockchain/types";

interface ResetResult {
    deletedBlocks: number;
    genesis: Block;
    operationId: string;
}

export function resetLab(token: string) {
    return requestJsonWithTrace<ResetResult>("/api/lab/reset", {
        method: "POST",
        headers: {
            Authorization: `Bearer ${token.trim()}`,
            "Content-Type": "application/json",
        },
        body: JSON.stringify({ confirmation: "RESET_CHAIN" }),
    });
}
