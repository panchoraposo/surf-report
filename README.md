# Surf Report (Chile) — OpenShift GitOps Demo

Surf forecast dashboard for Chilean spots (MVP: **Punta de Lobos, La Puntilla, Infiernillo, Matanzas, Maitencillo, Reñaca, Totoralillo**), designed to be installed on **OpenShift 4.20+** via **OpenShift GitOps (Argo CD)** and (optionally) **Ansible**.

This repo is meant to be a **live demo**: event-driven ingestion → persistence → scoring → modern UI, plus an optional LLM-based chatbot.

## Repository layout
- **`services/`**: Quarkus microservices (ingestion, API, scoring, MCP/chat)
- **`ui/dashboard/`**: React + Vite dashboard UI
- **`gitops/`**: Argo CD + Kustomize manifests (dev/prod overlays)
- **`ansible/`**: optional bootstrap (operators/namespaces/secrets placeholders)
- **`docs/`**: additional documentation and proofs

## Tech stack (and what it does in the demo)
### Platform / GitOps
- **OpenShift 4.20+**: target runtime for the demo.
- **OpenShift GitOps (Argo CD) + Kustomize**: installs and updates the full stack from `gitops/`.
- **Ansible (optional)**: cluster bootstrap for operators/namespaces/secrets placeholders.

### Event-driven data pipeline
- **WW3 via ERDDAP (public data)**: wave/swell model (height/period/direction + wind-sea).
- **Apache Kafka (AMQ Streams on OpenShift)**: event backbone for forecasts and score updates.
- **Red Hat build of Apicurio Registry**: schema registry for Kafka messages (JSON Schema).
- **PostgreSQL**: persistence for forecasts, spots, and score-related state.
- **Debezium / Kafka Connect (CDC)**: streams DB changes as events.

### Services (Quarkus)
- **`ww3-ingestor`**: fetches WW3 forecasts and publishes raw forecast events to Kafka (schema-registered).
- **`forecast-api`**: consumes events, persists to Postgres, enriches with wind/precip/daylight, and exposes HTTP APIs for the UI.
- **`surf-scorer`**: consumes spot updates (CDC) and produces explainable scores per spot/hour (with reasons).
- **`mcp-server`**: exposes tools via MCP (Model Context Protocol) for the chatbot.
- **`chat-agent`**: LangChain4j-based agent that calls MCP tools and (optionally) an LLM provider.

### UI
- **React + Vite + Tailwind**: modern dashboard experience.
- **Recharts**: interactive timeline charts (surfable windows, tide markers, “Top N” best hours).
- Surf “report” includes **wave/swell**, **wind**, **precipitation**, **daylight filtering**, and **swell energy (kW/m)**.

## Local demo (run it end-to-end)
### Prerequisites
- **Java 21+**, **Maven**, **Node 20+**, **Docker or Podman** (for Dev Services: Kafka/Postgres/Apicurio).

### Quick start (recommended)
Picks free ports so it does not clash with other local apps on `8080`/`5173`:

```bash
./scripts/run-local.sh
```

Then open the UI URL printed by the script. Stop with Ctrl+C or `./scripts/run-local.sh stop`.

### 1) Start the UI (manual)
```bash
cd ui/dashboard
npm install
npm run dev
```

### 2) Start `forecast-api` (recommended to start first)
`forecast-api` is the best “anchor” process during local dev because it can bring up shared Dev Services (Kafka/Registry/Postgres) depending on your configuration.

```bash
cd services/forecast-api
mvn -q quarkus:dev
```

### 3) (Optional) Start Ollama for the chatbot
```bash
cd local/ollama
docker compose up -d
```

### 4) Start `ww3-ingestor` and `surf-scorer`
In local dev, make sure **all services point to the same Kafka + Apicurio Registry**.

- If you let `forecast-api` start Dev Services, copy the **Kafka bootstrap servers** and **Apicurio Registry URL** from its log output and pass them to the other services.

Example (replace the placeholders with your actual values from logs):
```bash
# ww3-ingestor
cd services/ww3-ingestor
mvn -q quarkus:dev \
  -Dquarkus.kafka.devservices.enabled=false \
  -Dkafka.bootstrap.servers="localhost:<KAFKA_PORT>" \
  -Dapicurio.registry.url="http://localhost:<REGISTRY_PORT>/apis/registry/v3"

# surf-scorer
cd services/surf-scorer
mvn -q quarkus:dev \
  -Dquarkus.kafka.devservices.enabled=false \
  -Dkafka.bootstrap.servers="localhost:<KAFKA_PORT>" \
  -Dapicurio.registry.url="http://localhost:<REGISTRY_PORT>/apis/registry/v3"
```

### 5) Ingest data (WW3 → Kafka → Postgres)
`GET /ingest` is a status endpoint. To populate data locally:
- **POST** `http://localhost:8081/ingest/now` (recommended)
- or **GET** `http://localhost:8081/ingest/now` (demo convenience)

Once ingestion completes, refresh the UI and open a spot page to see the timeline, tide markers, surfable windows, and “Top N” best hours.

## Proofs / evidence
- Apicurio Registry test evidence: `docs/proofs/apicurio-registry-tests-2026-04-24.md`


