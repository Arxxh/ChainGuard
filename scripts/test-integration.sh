#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export TEST_DB_PASSWORD
TEST_DB_PASSWORD=$(openssl rand -hex 32)
test_project="chainguard-test-$$"
test_compose=(docker compose --env-file /dev/null -p "$test_project" -f "$PWD/compose.test.yaml")
cleanup() {
    "${test_compose[@]}" down --volumes >/dev/null
}

trap cleanup EXIT
"${test_compose[@]}" up -d --wait
test_address=$("${test_compose[@]}" port postgres 5432)
export TEST_DB_URL="jdbc:postgresql://$test_address/chainguard_test"
export TEST_DB_USER=chainguard_test
cd backend
mvn -B -ntp -Pintegration verify
