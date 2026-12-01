export async function requestJson<T>(path: string, options: RequestInit = {}): Promise<T> {
    const result = await requestJsonWithTrace<T>(path, options);
    return result.body;
}

export async function requestJsonWithTrace<T>(
    path: string,
    options: RequestInit = {},
): Promise<{ body: T; traceId: string | null }> {
    const response = await fetch(path, { ...options, cache: "no-store" });
    const body = await response.json();
    if (!response.ok) {
        throw new Error(body.detail ?? `La solicitud respondió HTTP ${response.status}.`);
    }
    return { body: body as T, traceId: response.headers.get("X-Trace-Id") };
}
