## Local Demo Guide (English)

This document is a more detailed (and copy/paste friendly) guide for running the full demo locally.

### What you will run
- **`forecast-api`**: API for the UI + local “anchor” service
- **`ww3-ingestor`**: pulls WW3 forecasts and publishes them to Kafka
- **`surf-scorer`**: consumes updates and produces explainable surf scores
- **`ui/dashboard`**: the web dashboard
- (Optional) **Ollama**: local LLM runtime used during chatbot development

### Prerequisites
- Java 21+
- Maven
- Node 20+
- Docker or Podman (recommended)

### Quick start (recommended)
This avoids port clashes with other local apps (Camel/Quarkus on `8080`, Vite on `5173`):

```bash
./scripts/run-local.sh
```

The script:
- binds the API/ingestor/scorer/UI to free ports in the `18080+` / `15173+` range
- starts `forecast-api` first (shared Kafka + Registry + Postgres)
- points `ww3-ingestor` and `surf-scorer` at that Kafka/Registry
- starts the UI with `VITE_API_BASE_URL` set to the API port
- triggers `POST /ingest/now`

Stop with Ctrl+C or:

```bash
./scripts/run-local.sh stop
```

Background mode: `./scripts/run-local.sh start --detach`

### Start the UI (manual)
```bash
cd ui/dashboard
npm install
npm run dev
```

### Start `forecast-api`
```bash
cd services/forecast-api
mvn -q quarkus:dev
```

### Optional: start Ollama
```bash
cd local/ollama
docker compose up -d
```

### Share Dev Services (Kafka + Registry) across services
When running multiple Quarkus services locally, you want **one Kafka + one Apicurio Registry**.

The easiest path is:
- start `forecast-api` first
- copy from its logs:
  - **Kafka bootstrap servers**
  - **Apicurio Registry URL**
- pass those values when starting `ww3-ingestor` and `surf-scorer`

Example (replace placeholders with real values):
```bash
export KAFKA_BOOTSTRAP="localhost:<KAFKA_PORT>"
export REGISTRY_URL="http://localhost:<REGISTRY_PORT>/apis/registry/v3"

cd services/ww3-ingestor
mvn -q quarkus:dev \
  -Dquarkus.kafka.devservices.enabled=false \
  -Dkafka.bootstrap.servers="$KAFKA_BOOTSTRAP" \
  -Dapicurio.registry.url="$REGISTRY_URL"
```

```bash
cd services/surf-scorer
mvn -q quarkus:dev \
  -Dquarkus.kafka.devservices.enabled=false \
  -Dkafka.bootstrap.servers="$KAFKA_BOOTSTRAP" \
  -Dapicurio.registry.url="$REGISTRY_URL"
```

### Ingest fresh forecast data
Trigger ingestion:
- POST `http://localhost:8081/ingest/now` (recommended)
- GET `http://localhost:8081/ingest/now` (demo convenience)

### Validate the demo flow
In the UI:
- open the dashboard home
- click a spot (e.g., Punta de Lobos)
- verify:
  - wave height + period + direction
  - wind/precipitation in tooltip
  - tide events (high/low) markers
  - daylight-filtered surfable windows
  - “Top N” best hours with reasons
  - swell energy (kW/m)

