export interface Block {
    index: number;
    timestamp: string;
    data: string;
    previousHash: string;
    hash: string;
    signature: string;
    signerKeyId: string;
}

export interface ValidationReport {
    valid: boolean;
    firstInvalidIndex: number | null;
    blocks: {
        index: number;
        status: string;
        checks: { type: string; algorithm: string; success: boolean }[];
    }[];
}

export interface CreatedBlock {
    operationId: string;
    block: Block;
}
