#!/usr/bin/env bash
set -euo pipefail

# Makes Testcontainers/DevServices talk to Podman on macOS.
# Usage: source dev/podman-env.sh

export TESTCONTAINERS_RYUK_DISABLED=true
export DOCKER_HOST="unix:///run/podman/podman.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE="/run/podman/podman.sock"

echo "Configured Testcontainers for Podman:"
echo "  DOCKER_HOST=$DOCKER_HOST"
