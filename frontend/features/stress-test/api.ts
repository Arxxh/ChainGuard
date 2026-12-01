import { requestJson, requestJsonWithTrace } from "@/shared/api/http";
import type { CreatedBlock, ValidationReport } from "../blockchain/types";
import type { StressClient } from "./types";

export function stressClient(token: string): StressClient {
    const headers = { Authorization: `Bearer ${token.trim()}` };
    return {
        async createBlock(data) {
            await requestJson<CreatedBlock>("/api/blocks", {
                method: "POST",
                headers: { ...headers, "Content-Type": "application/json" },
                body: JSON.stringify({ data }),
            });
        },
        verifyChain() {
            return requestJsonWithTrace<ValidationReport>("/api/chain/verify", { headers });
        },
    };
}
