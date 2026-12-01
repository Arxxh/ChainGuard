import { useCallback, useEffect, useRef, useState } from "react";
import { BLOCK_PAGE_SIZE, listBlocks } from "../api";
import type { Block } from "../types";

export function useBlockchain() {
    const [blocks, setBlocks] = useState<Block[]>([]);
    const [hasMore, setHasMore] = useState(false);
    const [error, setError] = useState("");
    const mounted = useRef(true);

    const refresh = useCallback(async (append = false, from = 0) => {
        try {
            const page = await listBlocks(from);
            if (mounted.current) {
                setBlocks((previous) => (append ? [...previous, ...page] : page));
                setHasMore(page.length === BLOCK_PAGE_SIZE);
                setError("");
            }
        } catch (error) {
            if (mounted.current) {
                setError(error instanceof Error ? error.message : "No se pudo cargar la cadena.");
            }
        }
    }, []);

    useEffect(() => {
        mounted.current = true;
        void refresh();
        return () => {
            mounted.current = false;
        };
    }, [refresh]);

    function loadMore() {
        return refresh(true, (blocks.at(-1)?.index ?? -1) + 1);
    }

    return { blocks, hasMore, error, refresh, loadMore };
}
