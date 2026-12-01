import assert from "node:assert/strict";
import test from "node:test";
import { runStressTest, verificationCounts } from "../features/stress-test/runStressTest.ts";

function report(count, invalid = false) {
    return {
        valid: !invalid,
        firstInvalidIndex: invalid ? 1 : null,
        blocks: Array.from({ length: count }, (_, index) => ({
            index,
            status: invalid && index === 1 ? "INVALID" : "VALID",
            checks: [
                { type: "VERIFY_HASH", success: !(invalid && index === 1), algorithm: "SHA-256" },
                { type: "VERIFY_SIGNATURE", success: true, algorithm: "Ed25519" },
            ],
        })),
    };
}

function options(overrides = {}) {
    return {
        count: 20,
        runId: "test-run",
        signal: new AbortController().signal,
        onProgress() {},
        ...overrides,
    };
}

test("creates the requested batch with at most four concurrent requests, then verifies", async () => {
    let active = 0;
    let maxActive = 0;
    const writes = [];
    let verifications = 0;
    const result = await runStressTest(
        options({
            client: {
                async createBlock(data) {
                    active += 1;
                    maxActive = Math.max(active, maxActive);
                    await new Promise((resolve) => setImmediate(resolve));
                    writes.push(data);
                    active -= 1;
                },
                async verifyChain() {
                    assert.equal(active, 0);
                    assert.equal(writes.length, 20);
                    verifications += 1;
                    return { body: report(21), traceId: "real-verification-trace" };
                },
            },
        }),
    );
    assert.equal(maxActive, 4);
    assert.equal(new Set(writes).size, 20);
    assert.equal(verifications, 1);
    assert.equal(result.phase, "completed");
    assert.equal(result.created, 20);
    assert.equal(result.traceId, "real-verification-trace");
    assert.deepEqual(verificationCounts(result.report), {
        blocks: 21,
        validHashes: 21,
        validSignatures: 21,
        complete: true,
    });
});

test("stopping waits for the in-flight writes and verifies the partial batch", async () => {
    const stop = new AbortController();
    let active = 0;
    let writes = 0;
    const result = await runStressTest(
        options({
            signal: stop.signal,
            onProgress(state) {
                if (state.created === 1) stop.abort();
            },
            client: {
                async createBlock() {
                    active += 1;
                    await new Promise((resolve) => setImmediate(resolve));
                    writes += 1;
                    active -= 1;
                },
                async verifyChain() {
                    assert.equal(active, 0);
                    return { body: report(writes + 1), traceId: null };
                },
            },
        }),
    );
    assert.equal(result.phase, "stopped");
    assert.equal(writes, 4);
    assert.equal(result.created, writes);
    assert.equal(result.failed, 0);
});

test("a failed creation is not retried and cannot turn into a successful batch", async () => {
    let calls = 0;
    let writes = 0;
    const result = await runStressTest(
        options({
            client: {
                async createBlock() {
                    const call = ++calls;
                    await new Promise((resolve) => setImmediate(resolve));
                    if (call === 1) throw new Error("Connection lost");
                    writes += 1;
                },
                async verifyChain() {
                    return { body: report(writes + 1), traceId: null };
                },
            },
        }),
    );
    assert.equal(calls, 4);
    assert.equal(result.phase, "failed");
    assert.equal(result.failed, 1);
    assert.equal(result.created, 3);
    assert.match(result.error, /Connection lost/);
    assert.equal(result.report.valid, true);
});

test("an invalid final hash fails the run and is counted separately from signatures", async () => {
    const result = await runStressTest(
        options({
            count: 1,
            client: {
                async createBlock() {},
                async verifyChain() {
                    return { body: report(2, true), traceId: null };
                },
            },
        }),
    );
    assert.equal(result.phase, "failed");
    assert.equal(verificationCounts(result.report).validHashes, 1);
    assert.equal(verificationCounts(result.report).validSignatures, 2);
});

test("a failed final verification does not claim the chain is valid", async () => {
    const result = await runStressTest(
        options({
            count: 1,
            client: {
                async createBlock() {},
                async verifyChain() {
                    throw new Error("HTTP 503");
                },
            },
        }),
    );
    assert.equal(result.phase, "failed");
    assert.equal(result.report, null);
    assert.equal(verificationCounts(result.report).complete, false);
});

test("missing signature checks cannot produce a successful verification", () => {
    const incomplete = report(1);
    incomplete.blocks[0].checks = incomplete.blocks[0].checks.slice(0, 1);
    assert.equal(verificationCounts(incomplete).complete, false);
});

test("out-of-range batch sizes are rejected before any API request", async () => {
    const client = {
        async createBlock() {
            assert.fail("Unexpected write");
        },
        async verifyChain() {
            assert.fail("Unexpected verification");
        },
    };
    for (const count of [0, 101, 1.5, NaN]) {
        await assert.rejects(() => runStressTest(options({ count, client })), /entre 1 y 100/);
    }
});
