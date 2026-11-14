#!/usr/bin/env bash
# Run the Surf Report demo locally on free ports (avoids 8080/8081/8082/5173/5005 clashes).
#
# Usage:
#   ./scripts/run-local.sh              # start, ingest, wait (Ctrl+C stops)
#   ./scripts/run-local.sh start --detach
#   ./scripts/run-local.sh stop
#   ./scripts/run-local.sh status
#
# Optional env:
#   SURF_API_PORT SURF_INGEST_PORT SURF_SCORER_PORT SURF_UI_PORT
#   SURF_PORT_BASE   first HTTP port to try for the API (default 18080)
#   SURF_NO_INGEST=1 skip POST /ingest/now
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${ROOT}/.local-run"
LOG_DIR="${RUN_DIR}/logs"
PID_DIR="${RUN_DIR}/pids"
ENV_FILE="${RUN_DIR}/env"

QUARKUS_DEV_FLAGS=(
  -Ddebug=false
  -Dquarkus.test.continuous-testing=disabled
  -Dquarkus.analytics.disabled=true
)

usage() {
  cat <<'EOF'
Surf Report local stack (port-safe)

  ./scripts/run-local.sh                 start + ingest + wait
  ./scripts/run-local.sh start           same as default
  ./scripts/run-local.sh start --detach  start in background
  ./scripts/run-local.sh start --no-ingest
  ./scripts/run-local.sh stop
  ./scripts/run-local.sh status

Ports default to 18080+ / 15173+ so they do not collide with Camel/Quarkus
apps on 8080–8085 or Vite on 5173. Override with SURF_*_PORT if needed.
EOF
}

log() { printf '==> %s\n' "$*"; }
die() { printf 'error: %s\n' "$*" >&2; exit 1; }

port_in_use() {
  local port="$1"
  lsof -nP -iTCP:"${port}" -sTCP:LISTEN >/dev/null 2>&1
}

find_free_port() {
  local start="$1"
  local port="$start"
  local max=$((start + 200))
  while (( port < max )); do
    if ! port_in_use "${port}"; then
      printf '%s\n' "${port}"
      return 0
    fi
    port=$((port + 1))
  done
  die "no free TCP port in ${start}-${max}"
}

require_cmd() {
  command -v "$1" >/dev/null 2>&1 || die "missing command: $1"
}

mkdir_run() {
  mkdir -p "${LOG_DIR}" "${PID_DIR}"
}

write_env() {
  cat >"${ENV_FILE}" <<EOF
SURF_API_PORT=${SURF_API_PORT}
SURF_INGEST_PORT=${SURF_INGEST_PORT}
SURF_SCORER_PORT=${SURF_SCORER_PORT}
SURF_UI_PORT=${SURF_UI_PORT}
SURF_UI_URL=http://127.0.0.1:${SURF_UI_PORT}
SURF_API_URL=http://127.0.0.1:${SURF_API_PORT}
SURF_INGEST_URL=http://127.0.0.1:${SURF_INGEST_PORT}
SURF_SCORER_URL=http://127.0.0.1:${SURF_SCORER_PORT}
SURF_KAFKA_BOOTSTRAP=${SURF_KAFKA_BOOTSTRAP:-}
SURF_REGISTRY_URL=${SURF_REGISTRY_URL:-}
EOF
}

load_env() {
  [[ -f "${ENV_FILE}" ]] || die "not running (missing ${ENV_FILE})"
  # shellcheck disable=SC1090
  set -a
  source "${ENV_FILE}"
  set +a
}

stop_tree() {
  local pid="$1"
  [[ -n "${pid}" ]] || return 0
  kill -0 "${pid}" >/dev/null 2>&1 || return 0
  local child
  while read -r child; do
    [[ -n "${child}" ]] && stop_tree "${child}"
  done < <(pgrep -P "${pid}" 2>/dev/null || true)
  kill "${pid}" >/dev/null 2>&1 || true
}

kill_port() {
  local port="$1"
  [[ -n "${port}" ]] || return 0
  local pids
  pids="$(lsof -t -nP -iTCP:"${port}" -sTCP:LISTEN 2>/dev/null || true)"
  [[ -n "${pids}" ]] || return 0
  local pid
  for pid in ${pids}; do
    log "stopping pid ${pid} on port ${port}"
    stop_tree "${pid}"
  done
}

stop_stack() {
  mkdir_run
  local name pid any=0
  for name in ui surf-scorer ww3-ingestor forecast-api; do
    if [[ -f "${PID_DIR}/${name}.pid" ]]; then
      pid="$(cat "${PID_DIR}/${name}.pid" 2>/dev/null || true)"
      rm -f "${PID_DIR}/${name}.pid"
      if [[ -n "${pid}" ]] && kill -0 "${pid}" >/dev/null 2>&1; then
        log "stopping ${name} (pid ${pid})"
        stop_tree "${pid}"
        any=1
      fi
    fi
  done
  if [[ -f "${ENV_FILE}" ]]; then
    # shellcheck disable=SC1090
    set -a
    source "${ENV_FILE}"
    set +a
    kill_port "${SURF_UI_PORT:-}"
    kill_port "${SURF_SCORER_PORT:-}"
    kill_port "${SURF_INGEST_PORT:-}"
    kill_port "${SURF_API_PORT:-}"
  fi
  if [[ "${any}" -eq 1 ]]; then
    sleep 1
    log "stopped previous stack"
  fi
}

cmd_status() {
  if [[ ! -f "${ENV_FILE}" ]]; then
    echo "not running"
    return 0
  fi
  load_env
  printf 'UI        %s\n' "${SURF_UI_URL}"
  printf 'API       %s\n' "${SURF_API_URL}"
  printf 'Ingestor  %s\n' "${SURF_INGEST_URL}"
  printf 'Scorer    %s\n' "${SURF_SCORER_URL}"
  [[ -n "${SURF_KAFKA_BOOTSTRAP}" ]] && printf 'Kafka     %s\n' "${SURF_KAFKA_BOOTSTRAP}"
  [[ -n "${SURF_REGISTRY_URL}" ]] && printf 'Registry  %s\n' "${SURF_REGISTRY_URL}"
  echo
  local name pid file
  for name in forecast-api ww3-ingestor surf-scorer ui; do
    file="${PID_DIR}/${name}.pid"
    if [[ -f "${file}" ]]; then
      pid="$(cat "${file}")"
      if kill -0 "${pid}" >/dev/null 2>&1; then
        printf '  %-16s running  pid %s\n' "${name}" "${pid}"
      else
        printf '  %-16s dead     pid %s\n' "${name}" "${pid}"
      fi
    else
      printf '  %-16s not started\n' "${name}"
    fi
  done
}

wait_log_pattern() {
  local file="$1"
  local pattern="$2"
  local timeout_s="${3:-180}"
  local elapsed=0
  while (( elapsed < timeout_s )); do
    if [[ -f "${file}" ]] && grep -E -q "${pattern}" "${file}"; then
      return 0
    fi
    sleep 1
    elapsed=$((elapsed + 1))
  done
  return 1
}

wait_http() {
  local url="$1"
  local timeout_s="${2:-90}"
  local elapsed=0
  while (( elapsed < timeout_s )); do
    if curl -sf -m 2 "${url}" >/dev/null 2>&1; then
      return 0
    fi
    sleep 1
    elapsed=$((elapsed + 1))
  done
  return 1
}

# Double-fork into a new session so the stack survives the launcher exiting.
start_detached() {
  local name="$1"
  local workdir="$2"
  shift 2
  local pidfile="${PID_DIR}/${name}.pid"
  local logfile="${LOG_DIR}/${name}.log"
  : >"${logfile}"
  python3 - "${logfile}" "${pidfile}" "${workdir}" "$@" <<'PY'
import os, sys, time
logfile, pidfile, workdir, *cmd = sys.argv[1:]
if os.fork() == 0:
    os.setsid()
    if os.fork() > 0:
        os._exit(0)
    os.chdir(workdir)
    logfd = os.open(logfile, os.O_WRONLY | os.O_CREAT | os.O_APPEND, 0o644)
    os.dup2(logfd, 1)
    os.dup2(logfd, 2)
    os.close(logfd)
    devnull = os.open(os.devnull, os.O_RDONLY)
    os.dup2(devnull, 0)
    os.close(devnull)
    with open(pidfile, "w") as fh:
        fh.write(str(os.getpid()))
        fh.flush()
        os.fsync(fh.fileno())
    os.execvp(cmd[0], cmd)
for _ in range(100):
    try:
        if os.path.getsize(pidfile) > 0:
            sys.exit(0)
    except OSError:
        pass
    time.sleep(0.05)
sys.exit(1)
PY
  log "started ${name} (pid $(cat "${pidfile}")) log=${logfile}"
}

start_bg() {
  local name="$1"
  shift
  start_detached "${name}" "${ROOT}" "$@"
}

start_quarkus() {
  local name="$1"
  local dir="$2"
  shift 2
  local cmd="./mvnw"
  if [[ ! -x "${dir}/mvnw" ]]; then
    cmd="mvn"
  fi
  start_detached "${name}" "${dir}" "${cmd}" -q quarkus:dev "${QUARKUS_DEV_FLAGS[@]}" "$@"
}

pick_ports() {
  local base="${SURF_PORT_BASE:-18080}"
  SURF_API_PORT="${SURF_API_PORT:-$(find_free_port "${base}")}"
  SURF_INGEST_PORT="${SURF_INGEST_PORT:-$(find_free_port $((SURF_API_PORT + 1)))}"
  SURF_SCORER_PORT="${SURF_SCORER_PORT:-$(find_free_port $((SURF_INGEST_PORT + 1)))}"
  SURF_UI_PORT="${SURF_UI_PORT:-$(find_free_port "${SURF_UI_PORT_BASE:-15173}")}"
}

configure_container_runtime() {
  export TESTCONTAINERS_RYUK_DISABLED="${TESTCONTAINERS_RYUK_DISABLED:-true}"

  local sock=""
  if command -v podman >/dev/null 2>&1; then
    if ! podman info >/dev/null 2>&1; then
      log "Podman is installed but not ready; trying 'podman machine start'"
      podman machine start >/dev/null 2>&1 || true
    fi
    sock="$(podman machine inspect --format '{{.ConnectionInfo.PodmanSocket.Path}}' 2>/dev/null || true)"
  fi

  if [[ -n "${sock}" && -S "${sock}" ]]; then
    export DOCKER_HOST="unix://${sock}"
    unset TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE || true
    log "using Podman socket ${DOCKER_HOST}"
    return 0
  fi

  if [[ -n "${DOCKER_HOST:-}" ]]; then
    local host_path="${DOCKER_HOST#unix://}"
    if [[ "${DOCKER_HOST}" == unix://* && ! -S "${host_path}" ]]; then
      log "ignoring invalid DOCKER_HOST=${DOCKER_HOST}"
      unset DOCKER_HOST
    fi
  fi

  if command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1; then
    log "using Docker"
    return 0
  fi

  die "no working container runtime (Podman/Docker). Start Podman Machine or Docker Desktop."
}

prepare_runtime() {
  require_cmd java
  require_cmd curl
  require_cmd lsof
  require_cmd npm
  require_cmd python3
  if ! command -v mvn >/dev/null 2>&1 && [[ ! -x "${ROOT}/services/forecast-api/mvnw" ]]; then
    die "Maven not found (and no ./mvnw)"
  fi
  configure_container_runtime
}

start_stack() {
  local ingest=1
  local detach=0
  while [[ $# -gt 0 ]]; do
    case "$1" in
      --detach|-d) detach=1 ;;
      --no-ingest) ingest=0 ;;
      --ingest) ingest=1 ;;
      -h|--help) usage; exit 0 ;;
      *) die "unknown option: $1" ;;
    esac
    shift
  done
  if [[ "${SURF_NO_INGEST:-0}" == "1" ]]; then
    ingest=0
  fi

  prepare_runtime
  mkdir_run
  stop_stack
  pick_ports

  log "ports  api=${SURF_API_PORT} ingest=${SURF_INGEST_PORT} scorer=${SURF_SCORER_PORT} ui=${SURF_UI_PORT}"
  write_env

  start_quarkus forecast-api "${ROOT}/services/forecast-api" \
    -Dquarkus.http.port="${SURF_API_PORT}"

  local api_log="${LOG_DIR}/forecast-api.log"
  log "waiting for forecast-api (HTTP + Kafka + Registry)…"
  if ! wait_log_pattern "${api_log}" "Listening on: http://0\\.0\\.0\\.0:${SURF_API_PORT}" 300; then
    tail -n 80 "${api_log}" >&2 || true
    die "forecast-api did not listen on ${SURF_API_PORT} (see ${api_log})"
  fi

  SURF_KAFKA_BOOTSTRAP="$(
    grep -Eo 'kafka.bootstrap.servers=OUTSIDE://localhost:[0-9]+' "${api_log}" 2>/dev/null | tail -n1 | sed 's/^kafka.bootstrap.servers=//' || true
  )"
  if [[ -z "${SURF_KAFKA_BOOTSTRAP}" ]]; then
    SURF_KAFKA_BOOTSTRAP="$(
      grep -Eo "connected to Kafka brokers '[^']+'" "${api_log}" 2>/dev/null | tail -n1 | sed -E "s/.*'([^']+)'.*/\1/" || true
    )"
  fi
  if [[ -z "${SURF_KAFKA_BOOTSTRAP}" ]]; then
    local kafka_port
    kafka_port="$(sed -nE 's/.*redpanda.*Connecting to: localhost:([0-9]+).*/\1/p' "${api_log}" | tail -n1)"
    [[ -n "${kafka_port}" ]] && SURF_KAFKA_BOOTSTRAP="localhost:${kafka_port}"
  fi

  SURF_REGISTRY_URL="$(grep -Eo 'http://localhost:[0-9]+/apis/registry/v3' "${api_log}" 2>/dev/null | tail -n1 || true)"
  if [[ -z "${SURF_REGISTRY_URL}" ]]; then
    local registry_port
    registry_port="$(sed -nE 's/.*apicurio-registry.*Connecting to: localhost:([0-9]+).*/\1/p' "${api_log}" | tail -n1)"
    [[ -n "${registry_port}" ]] && SURF_REGISTRY_URL="http://localhost:${registry_port}/apis/registry/v3"
  fi

  [[ -n "${SURF_KAFKA_BOOTSTRAP}" ]] || die "could not parse Kafka bootstrap from ${api_log}"
  [[ -n "${SURF_REGISTRY_URL}" ]] || die "could not parse Registry URL from ${api_log}"
  write_env
  log "Kafka ${SURF_KAFKA_BOOTSTRAP}"
  log "Registry ${SURF_REGISTRY_URL}"

  local kafka_flags=(
    -Dquarkus.kafka.devservices.enabled=false
    -Dkafka.bootstrap.servers="${SURF_KAFKA_BOOTSTRAP}"
    -Dquarkus.apicurio-registry.devservices.enabled=false
    -Dmp.messaging.connector.smallrye-kafka.apicurio.registry.url="${SURF_REGISTRY_URL}"
  )

  start_quarkus ww3-ingestor "${ROOT}/services/ww3-ingestor" \
    -Dquarkus.http.port="${SURF_INGEST_PORT}" \
    "${kafka_flags[@]}"

  start_quarkus surf-scorer "${ROOT}/services/surf-scorer" \
    -Dquarkus.http.port="${SURF_SCORER_PORT}" \
    "${kafka_flags[@]}"

  wait_log_pattern "${LOG_DIR}/ww3-ingestor.log" "Listening on: http://0\\.0\\.0\\.0:${SURF_INGEST_PORT}" 120 \
    || die "ingestor did not listen on ${SURF_INGEST_PORT} (see ${LOG_DIR}/ww3-ingestor.log)"
  wait_log_pattern "${LOG_DIR}/surf-scorer.log" "Listening on: http://0\\.0\\.0\\.0:${SURF_SCORER_PORT}" 120 \
    || die "scorer did not listen on ${SURF_SCORER_PORT} (see ${LOG_DIR}/surf-scorer.log)"

  if [[ ! -d "${ROOT}/ui/dashboard/node_modules" ]]; then
    log "npm install (ui/dashboard)"
    (cd "${ROOT}/ui/dashboard" && npm install)
  fi

  start_bg ui env \
    "VITE_API_BASE_URL=http://127.0.0.1:${SURF_API_PORT}" \
    npm run dev --prefix "${ROOT}/ui/dashboard" -- \
    --host 127.0.0.1 --port "${SURF_UI_PORT}" --strictPort

  log "waiting for HTTP endpoints…"
  wait_http "http://127.0.0.1:${SURF_API_PORT}/api/spots" 60 || die "API /api/spots failed"
  wait_log_pattern "${LOG_DIR}/ui.log" "Local:" 30 || die "UI failed to start (see ${LOG_DIR}/ui.log)"

  if [[ "${ingest}" -eq 1 ]]; then
    log "POST /ingest/now (WW3 can take ~20–90s)…"
    if ! curl -sf -m 180 -X POST "http://127.0.0.1:${SURF_INGEST_PORT}/ingest/now"; then
      echo
      log "ingest failed or timed out; UI is up, retry: curl -X POST ${SURF_INGEST_URL}/ingest/now"
    else
      echo
    fi
  fi

  echo
  cat <<EOF
Surf Report is running

  UI        http://127.0.0.1:${SURF_UI_PORT}
  API       http://127.0.0.1:${SURF_API_PORT}
  Ingestor  http://127.0.0.1:${SURF_INGEST_PORT}   POST /ingest/now
  Scorer    http://127.0.0.1:${SURF_SCORER_PORT}

Logs: ${LOG_DIR}
Stop: ./scripts/run-local.sh stop
EOF

  if [[ "${detach}" -eq 1 ]]; then
    return 0
  fi

  log "Ctrl+C stops the stack"
  trap 'echo; stop_stack; exit 0' INT TERM
  while true; do
    sleep 3600
  done
}

main() {
  local cmd="${1:-start}"
  if [[ $# -gt 0 ]]; then
    shift
  fi
  case "${cmd}" in
    start) start_stack "$@" ;;
    stop) stop_stack ;;
    status) cmd_status ;;
    help|-h|--help) usage ;;
    *)
      # allow `./scripts/run-local.sh --detach`
      if [[ "${cmd}" == --* ]]; then
        start_stack "${cmd}" "$@"
      else
        usage
        die "unknown command: ${cmd}"
      fi
      ;;
  esac
}

main "$@"
