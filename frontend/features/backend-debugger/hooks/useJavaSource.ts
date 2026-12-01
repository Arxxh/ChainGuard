import { useEffect, useState } from "react";
import { readJavaSource } from "../api";
import type { JavaSource } from "../types";

export function useJavaSource(className: string | null | undefined, token: string) {
    const [source, setSource] = useState<JavaSource | null>(null);
    const [error, setError] = useState("");

    useEffect(() => {
        setSource(null);
        setError("");
        if (!className || !token.trim()) {
            return;
        }
        const abort = new AbortController();
        readJavaSource(className, token.trim(), abort.signal)
            .then(setSource)
            .catch((error) => {
                if (error.name !== "AbortError") {
                    setError(error.message);
                }
            });
        return () => abort.abort();
    }, [className, token]);

    return { source, error };
}
