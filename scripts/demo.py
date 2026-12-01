#!/usr/bin/env python3
"""Small MVP demonstration against the real Docker API; Python standard library only."""
import json
import os
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
BASE = os.environ.get("CHAINGUARD_URL", "http://localhost:18080").rstrip("/")


def request(path, data=None, token=None):
    headers = {"Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    body = None
    if data is not None:
        body = json.dumps(data).encode("utf-8")
    with urlopen(Request(BASE + path, data=body, headers=headers), timeout=30) as response:
        return json.load(response)


def main():
    token_path = Path(os.environ.get("CHAINGUARD_TOKEN_FILE", str(ROOT / ".secrets/write-token")))
    token = token_path.read_text().strip()
    created = request("/api/blocks", {"data": "Demostración MVP de ChainGuard"}, token)
    block = created["block"]
    stored = request(f"/api/blocks/{block['index']}")
    verification = request(f"/api/blocks/{block['index']}/verification")
    chain = request("/api/chain/verify")
    trace = request(f"/api/operations/{created['operationId']}/trace")
    signature = next(c for c in verification["block"]["checks"] if c["type"] == "VERIFY_SIGNATURE")
    if not (stored == block and chain["valid"] and signature["success"] and trace["events"]):
        raise RuntimeError("The MVP flow did not pass verification")

    simulation = request(
        "/api/simulations/tamper",
        {
            "index": block["index"],
            "data": "Datos modificados en una copia temporal",
        },
        token,
    )

    original_valid = simulation["originalVerification"]["valid"]
    simulated_valid = simulation["simulatedVerification"]["valid"]
    detected_index = simulation["simulatedVerification"]["firstInvalidIndex"]
    saved_block = request(f"/api/blocks/{block['index']}")
    saved_chain = request("/api/chain/verify")

    if not original_valid or simulated_valid or detected_index != block["index"]:
        raise RuntimeError("The simulated alteration was not detected")

    if saved_block != block or not saved_chain["valid"]:
        raise RuntimeError("The persisted chain changed during the simulation")

    summary = {
        "blockIndex": block["index"],
        "hash": block["hash"],
        "signatureValid": signature["success"],
        "chainValid": saved_chain["valid"],
        "simulatedChainValid": simulated_valid,
        "tamperingDetectedAt": detected_index,
        "storedBlockUnchanged": saved_block == block,
        "traceEvents": len(trace["events"]),
        "operationId": created["operationId"],
        "simulationOperationId": simulation["operationId"],
    }

    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    try:
        main()
    except HTTPError as error:
        raise SystemExit(f"API returned HTTP {error.code}")
    except (OSError, URLError, RuntimeError) as error:
        raise SystemExit(f"Demo failed: {error}")
