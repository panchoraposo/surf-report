#!/usr/bin/env bash
# Makes Testcontainers/DevServices talk to Podman.
# Usage: source dev/podman-env.sh

export TESTCONTAINERS_RYUK_DISABLED=true

if [[ "$(uname -s)" == "Darwin" ]] && command -v podman >/dev/null 2>&1; then
  _surf_sock="$(podman machine inspect --format '{{.ConnectionInfo.PodmanSocket.Path}}' 2>/dev/null || true)"
  if [[ -n "${_surf_sock}" && -S "${_surf_sock}" ]]; then
    export DOCKER_HOST="unix://${_surf_sock}"
    unset TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE 2>/dev/null || true
  fi
  unset _surf_sock
fi

if [[ -z "${DOCKER_HOST:-}" ]]; then
  export DOCKER_HOST="unix:///run/podman/podman.sock"
  export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE="/run/podman/podman.sock"
fi

echo "Configured Testcontainers for Podman:"
echo "  DOCKER_HOST=$DOCKER_HOST"
