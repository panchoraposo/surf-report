# Evidencia: Apicurio Registry en uso (2026-04-24)

Este documento deja evidencia reproducible de que los servicios Quarkus están **usando Apicurio Registry** (JSON Schema) y que se ejecutaron pruebas locales.

## Servicios integrados al Registry

- `services/ww3-ingestor`: produce `forecast.ww3.raw` con `JsonSchemaKafkaSerializer` y auto-registra schema.
- `services/forecast-api`: consume `forecast.ww3.raw` con `JsonSchemaKafkaDeserializer`.
- `services/surf-scorer`: produce `spot.score.updated` con `JsonSchemaKafkaSerializer` y auto-registra schema.

## Pruebas ejecutadas (local)

### 1) `ww3-ingestor` (incluye smoke test de registry)

```bash
cd services/ww3-ingestor
./mvnw test
```

Evidencia clave (extracto del log):

- Dev Services levantó Apicurio Registry en modo test.
- El test `SchemaRegistrySmokeTest` **publica un evento** en Kafka y valida que el Registry **tiene artifacts registrados** a través del endpoint de búsqueda.

Ejemplo de línea observada en la salida:

`Dev Services for Apicurio Registry started. The registry is available at http://localhost:45177/apis/registry/v3`

### 2) `forecast-api`

```bash
cd services/forecast-api
./mvnw test
```

Evidencia clave (extracto del log):

`Dev Services for Apicurio Registry started. The registry is available at http://localhost:<PORT>/apis/registry/v3`

### 3) `surf-scorer`

```bash
cd services/surf-scorer
./mvnw test
```

Evidencia clave (extracto del log):

`Dev Services for Apicurio Registry started. The registry is available at http://localhost:<PORT>/apis/registry/v3`

