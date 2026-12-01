import type { NextRequest } from "next/server";

// Same-origin proxy: credentials are supplied by the user, never bundled or logged.
async function proxy(request: NextRequest, context: { params: Promise<{ path: string[] }> }) {
    const { path } = await context.params;
    const base = process.env.BACKEND_URL ?? "http://127.0.0.1:18080";
    const target = new URL(`/api/${path.map(encodeURIComponent).join("/")}`, base);
    target.search = request.nextUrl.search;

    const headers = new Headers();
    for (const name of ["Authorization", "Content-Type", "X-Debug-Id", "X-Debug-Mode"]) {
        const value = request.headers.get(name);
        if (value) {
            headers.set(name, value);
        }
    }

    try {
        const upstream = await fetch(target, {
            method: request.method,
            headers,
            body: request.method === "POST" ? await request.text() : undefined,
            cache: "no-store",
            redirect: "error",
            signal: request.signal,
        });
        return new Response(upstream.body, {
            status: upstream.status,
            headers: {
                "Content-Type": upstream.headers.get("Content-Type") ?? "application/json",
                "Cache-Control": "no-store",
                "X-Content-Type-Options": "nosniff",
                ...(upstream.headers.get("X-Trace-Id")
                    ? { "X-Trace-Id": upstream.headers.get("X-Trace-Id")! }
                    : {}),
            },
        });
    } catch {
        return Response.json(
            { detail: "No se pudo contactar al backend Spring Boot." },
            { status: 502 },
        );
    }
}

export { proxy as GET, proxy as POST };
