#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
command -v openssl >/dev/null
mkdir -p .secrets
chmod 700 .secrets
if [[ ! -f .secrets/signing-private.der ]]; then
    openssl genpkey -algorithm Ed25519 -outform DER -out .secrets/signing-private.der.tmp
    mv .secrets/signing-private.der.tmp .secrets/signing-private.der
fi
if [[ ! -f .secrets/signing-public.der ]]; then
    openssl pkey -inform DER -in .secrets/signing-private.der -pubout -outform DER -out .secrets/signing-public.der
fi

if [[ ! -f .secrets/write-token ]]; then
    openssl rand -hex 32 > .secrets/write-token
fi

if [[ ! -f .secrets/db-password ]]; then
    openssl rand -hex 32 > .secrets/db-password
fi

chmod 600 .secrets/*
if [[ ! -f .env ]]; then
    cat > .env <<EOF
BACKEND_PORT=18080
DB_NAME=chainguard
DB_USER=chainguard
LOCAL_UID=$(id -u)
LOCAL_GID=$(id -g)
SECRET_DIR=./.secrets
EOF
fi
echo "Local secrets ready. Existing files were preserved. Start with: docker compose up --build -d --wait"
