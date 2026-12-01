#!/usr/bin/env python3
"""Verify real HTTP, JDBC, cryptographic spans and JVM metrics; never creates a block."""

import argparse
import json
import math
import os
import statistics
import time
from datetime import datetime, timezone
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urlparse
from urllib.request import Request, urlopen
from uuid import uuid4

ROOT = Path(__file__).resolve().parents[1]
SERVICE = "chainguard-backend"


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def local_url(value):
    parsed = urlparse(value)
    require(parsed.scheme == "http" and parsed.hostname in {"localhost", "127.0.0.1", "::1"},
            "This verification only sends requests to the local lab")
    return value.rstrip("/")


def request(base, path, body=None, token=None):
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    if body is not None:
        headers["Content-Type"] = "application/json"
    payload = None if body is None else json.dumps(body).encode()
    with urlopen(Request(base + path, data=payload, headers=headers), timeout=20) as response:
        return json.load(response), response.headers.get("X-Trace-Id")


def wait_for(read, accepted, description, timeout=40):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            result = read()
            if accepted(result):
                return result
        except HTTPError as error:
            if error.code not in {404, 503}:
                raise
        time.sleep(0.5)
    raise RuntimeError("Timed out waiting for " + description)


def all_blocks(base):
    blocks = []
    start = 0
    while True:
        page, _ = request(base, f"/api/blocks?from={start}&limit=500")
        blocks.extend(page)
        if len(page) < 500:
            return blocks
        start = page[-1]["index"] + 1


def tags(span):
    return {tag["key"]: tag.get("value") for tag in span.get("tags", [])}


def collect_trace(jaeger, trace_id):
    require(trace_id is not None and len(trace_id) == 32, "Backend did not return an OpenTelemetry trace ID")
    response = wait_for(
        lambda: request(jaeger, "/api/traces/" + trace_id)[0],
        lambda data: bool(data.get("data")) and any(
            span.get("operationName", "").startswith("GET ")
            or span.get("operationName", "").startswith("POST ")
            for span in data["data"][0].get("spans", [])),
        "completed HTTP trace in Jaeger",
    )
    trace = response["data"][0]
    require(any(process.get("serviceName") == SERVICE for process in trace["processes"].values()),
            "Jaeger trace does not belong to the backend")
    return response, trace["spans"]


def crypto_summary(spans):
    summary = {}
    for algorithm in ["SHA-256", "Ed25519"]:
        matching = [span for span in spans if tags(span).get("crypto.algorithm") == algorithm]
        require(matching, "Missing real cryptographic spans for " + algorithm)
        durations = sorted(span["duration"] / 1000 for span in matching)
        summary[algorithm] = {
            "spans": len(matching),
            "failed_verifications": sum(tags(span).get("crypto.success") is False for span in matching),
            "mean_observed_ms": statistics.mean(durations),
            "p95_observed_ms": durations[math.ceil(len(durations) * 0.95) - 1],
        }
    return summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--backend", default=os.getenv("CHAINGUARD_URL", "http://localhost:18080"))
    parser.add_argument("--jaeger", default="http://localhost:16686")
    parser.add_argument("--prometheus", default="http://localhost:19090")
    parser.add_argument("--output", type=Path, default=ROOT / "docs/evidence/telemetry")
    args = parser.parse_args()
    backend, jaeger, prometheus = map(local_url, [args.backend, args.jaeger, args.prometheus])
    token_path = Path(os.getenv("CHAINGUARD_TOKEN_FILE", str(ROOT / ".secrets/write-token")))
    token = token_path.read_text().strip()
    saved = all_blocks(backend)
    require(saved, "The chain must contain its genesis")

    # Requests run at normal speed. Manual debugger pauses would distort the HTTP duration.
    for _ in range(3):
        valid_report, valid_id = request(backend, "/api/chain/verify")
        require(valid_report["valid"], "The stored chain is not valid")

    marker = "isolated-telemetry-check-" + str(uuid4())
    simulation, tamper_id = request(backend, "/api/simulations/tamper",
                                  {"index": saved[-1]["index"], "data": marker}, token)
    require(simulation["originalVerification"]["valid"], "The original snapshot was not valid")
    require(not simulation["simulatedVerification"]["valid"], "Tampering was not detected")
    require(simulation["simulatedVerification"]["firstInvalidIndex"] == saved[-1]["index"],
            "Wrong tampering position")
    require(all_blocks(backend) == saved, "The persisted history changed during verification")

    valid_json, valid_spans = collect_trace(jaeger, valid_id)
    tamper_json, tamper_spans = collect_trace(jaeger, tamper_id)
    require(any(tags(span).get("db.system.name", tags(span).get("db.system")) == "postgresql"
                for span in valid_spans), "No JDBC PostgreSQL span was exported")
    require(any(tags(span).get("crypto.success") is False for span in tamper_spans),
            "Jaeger does not contain the failed cryptographic validation")
    for trace in [valid_json, tamper_json]:
        serialized = json.dumps(trace)
        require(token not in serialized and marker not in serialized, "Sensitive input appeared in exported telemetry")

    selector = '{service_name="' + SERVICE + '",process_pid="1"}'
    expressions = {
        "jvm_memory_bytes": "sum(jvm_memory_used_bytes" + selector + ")",
        "jvm_cpu_ratio": "sum(jvm_cpu_recent_utilization_ratio" + selector + ")",
        "http_requests": "sum(http_server_request_duration_seconds_count" + selector + ")",
    }
    metrics = {}
    for name, expression in expressions.items():
        result = wait_for(
            lambda: request(prometheus, "/api/v1/query?" + urlencode({"query": expression}))[0],
            lambda data: bool(data.get("data", {}).get("result")),
            name + " exported by the Java agent",
        )
        metrics[name] = {"promql": expression, "sample": result["data"]["result"]}

    require(float(metrics["jvm_memory_bytes"]["sample"][0]["value"][1]) > 0, "Invalid JVM memory metric")
    require(float(metrics["http_requests"]["sample"][0]["value"][1]) > 0, "HTTP metrics did not record real requests")
    summary = {
        "verified_at_utc": datetime.now(timezone.utc).isoformat(),
        "service": SERVICE,
        "stored_blocks": len(saved),
        "new_blocks_created": 0,
        "persisted_history_unchanged": True,
        "valid_chain_trace_id": valid_id,
        "tampering_trace_id": tamper_id,
        "valid_chain_operation_id": valid_report["operationId"],
        "tampering_operation_id": simulation["operationId"],
        "tampering_detected_at": simulation["simulatedVerification"]["firstInvalidIndex"],
        "valid_chain_crypto": crypto_summary(valid_spans),
        "tampering_crypto": crypto_summary(tamper_spans),
        "measurement_note": "Instrumented local observations, not a benchmark; no manual pauses used.",
    }
    args.output.mkdir(parents=True, exist_ok=True)
    for filename, content in {"summary.json": summary, "metrics.json": metrics,
                              "valid-chain-trace.json": valid_json, "tampering-trace.json": tamper_json}.items():
        (args.output / filename).write_text(json.dumps(content, indent=4) + "\n")
    print(json.dumps(summary, indent=4))
    print("Evidence written to " + str(args.output))


if __name__ == "__main__":
    try:
        main()
    except HTTPError as error:
        raise SystemExit("Telemetry verification failed: HTTP " + str(error.code))
    except (OSError, URLError, RuntimeError) as error:
        raise SystemExit("Telemetry verification failed: " + str(error))
