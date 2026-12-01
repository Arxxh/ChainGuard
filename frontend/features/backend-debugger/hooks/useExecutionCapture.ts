import { useEffect, useRef, useState } from "react";
import { controlExecution, executeObserved, readCapture } from "../api";
import type { Capture, ExecutionCommand } from "../types";

export function useExecutionCapture() {
    const [capture, setCapture] = useState<Capture | null>(null);
    const [busy, setBusy] = useState(false);
    const [commanding, setCommanding] = useState(false);
    const [error, setError] = useState("");
    const [notice, setNotice] = useState("Selecciona una operación para observar el backend.");
    const mounted = useRef(true);
    const running = useRef(false);
    const lastControlledPause = useRef(-1);

    useEffect(() => {
        mounted.current = true;
        return () => {
            mounted.current = false;
        };
    }, []);

    async function run<T>(
        path: string,
        method: "GET" | "POST",
        token: string,
        data?: string,
    ): Promise<T | undefined> {
        if (running.current || !token.trim()) {
            setError("Introduce el token local y espera a que termine la operación actual.");
            return;
        }
        running.current = true;
        setBusy(true);
        setCapture(null);
        lastControlledPause.current = -1;
        setError("");
        setNotice("Esperando la primera pausa real del backend…");
        const id = crypto.randomUUID();
        let requestFinished = false;
        let captureSeen = false;

        async function pollOnce(): Promise<boolean> {
            const snapshot = await readCapture(id, token.trim());
            if (snapshot && mounted.current) {
                captureSeen = true;
                setCapture(snapshot);
            }
            return snapshot?.finished ?? false;
        }

        async function pollWhileRunning() {
            try {
                while (!requestFinished && mounted.current) {
                    if (await pollOnce()) {
                        return;
                    }
                    await new Promise((resolve) => setTimeout(resolve, 200));
                }
            } catch (error) {
                if (mounted.current) {
                    setError(
                        error instanceof Error ? error.message : "Falló la lectura de eventos.",
                    );
                }
            }
        }

        const polling = pollWhileRunning();
        try {
            const result = await executeObserved<T>(path, method, token.trim(), id, data);
            if (mounted.current) {
                setNotice(
                    "Operación terminada. Puedes revisar sus etapas y abrir el detalle técnico.",
                );
            }
            return result;
        } catch (error) {
            if (mounted.current) {
                setError(error instanceof Error ? error.message : "La operación falló.");
                setNotice("La operación falló. Revisa los eventos capturados.");
            }
        } finally {
            requestFinished = true;
            await polling;
            try {
                if (mounted.current) {
                    await pollOnce();
                    if (!captureSeen) {
                        setError(
                            (previous) =>
                                previous ||
                                "No hay captura. Revisa el token y BACKEND_DEBUG_ENABLED=true.",
                        );
                    }
                }
            } catch (error) {
                if (mounted.current) {
                    setError(
                        error instanceof Error ? error.message : "No se pudo finalizar la captura.",
                    );
                }
            }
            running.current = false;
            if (mounted.current) {
                setBusy(false);
            }
        }
    }

    async function control(command: ExecutionCommand, token: string) {
        if (
            !capture?.pause ||
            commanding ||
            capture.pause.sequence <= lastControlledPause.current
        ) {
            return;
        }
        setCommanding(true);
        setError("");
        const sequence = capture.pause.sequence;
        try {
            await controlExecution(capture.id, token.trim(), sequence, command);
            lastControlledPause.current = sequence;
            setCapture((previous) =>
                previous?.pause?.sequence === sequence ? { ...previous, pause: null } : previous,
            );
        } catch (error) {
            setError(error instanceof Error ? error.message : "No se pudo enviar la instrucción.");
        } finally {
            setCommanding(false);
        }
    }

    const canControl =
        !!capture?.pause && capture.pause.sequence > lastControlledPause.current && !commanding;
    function clear(message = "Selecciona una operación para observar el backend.") {
        setCapture(null);
        setError("");
        setNotice(message);
        lastControlledPause.current = -1;
    }
    return { capture, busy, error, notice, run, control, commanding, canControl, clear };
}
