import { requestJson } from "../../shared/api/http";
import type { Block } from "./types";

export const BLOCK_PAGE_SIZE = 100;

export function listBlocks(from = 0): Promise<Block[]> {
    return requestJson(`/api/blocks?from=${from}&limit=${BLOCK_PAGE_SIZE}`);
}
