# Event Ledger — Take-Home Project Design Document

## Overview

A distributed **Event Ledger** system composed of two independent microservices that process financial transaction events with **idempotency**, **out-of-order tolerance**, **distributed tracing**, **resiliency**, and **observability**.

---

## Technology Stack

| Layer | Technology | Rationale |
|---|---|---|
| Language | **Java 21** | Latest LTS with virtual threads, pattern matching, records |
| Framework | **Spring Boot 3.4+** | Production-grade, auto-config, mature ecosystem |
| Build | **Maven** | Standard in enterprise Java |
| Service Communication | **REST (Spring Web)** | Synchronous HTTP between services |
| Databases | **H2 (in-memory)** per service | Lightweight, embedded, no external deps |
| Resilience | **Resilience4j** (Circuit Breaker) | Industry standard, Spring Boot integration |
| Distributed Tracing | **OpenTelemetry** (OTel SDK + propagation) | Vendor-neutral, preferred per spec |
| Structured Logging | **Logback + JSON encoder** (logstash-logback-encoder) | JSON logs with trace IDs |
| Metrics | **Micrometer** (bundled with Spring Boot Actuator) | Custom metrics, Prometheus-ready |
| Testing | **JUnit 5 + Mockito + Testcontainers + WireMock** | Unit, integration, resilience tests |
| Containerization | **Docker + Docker Compose** | Spec-preferred for local runs |
| Validation | **Jakarta Bean Validation** | Declarative input validation |

---

## Architecture

```
                        ┌──────────────────────────────────┐
                        │         Event Gateway API         │
                        │    (Spring Boot, port 8080)       │
                        │  - REST endpoints                │
                        │  - Idempotency store (H2)         │
                        │  - Validation                     │
                        │  - Circuit Breaker (Resilience4j) │
                        │  - OpenTelemetry tracing          │
                        │  - Structured JSON logging        │
                        └──────────┬───────────────────────┘
                                   │ REST (sync)
                                   │ traceparent header
                                   ▼
                        ┌──────────────────────────────────┐
                        │         Account Service           │
                        │    (Spring Boot, port 8081)       │
                        │  - Account balances               │
                        │  - Transaction history (H2)       │
                        │  - OpenTelemetry tracing          │
                        │  - Structured JSON logging        │
                        └──────────────────────────────────┘
```

- **Each service has its own H2 in-memory database** — no shared state.
- Communication is synchronous REST with trace context propagated via `traceparent` header (W3C Trace Context).

---

## Data Models

### Event (Gateway Service — `events` table)

| Column | Type | Notes |
|---|---|---|
| `event_id` | VARCHAR (PK) | Unique event identifier |
| `account_id` | VARCHAR | Account this event belongs to |
| `type` | VARCHAR | `CREDIT` or `DEBIT` |
| `amount` | DECIMAL | Positive number |
| `currency` | VARCHAR | e.g., `USD` |
| `event_timestamp`| TIMESTAMP | Original event time |
| `metadata` | JSON / TEXT | Optional additional context |
| `received_at` | TIMESTAMP | When the Gateway received it |

### Transaction (Account Service — `transactions` table)

| Column | Type | Notes |
|---|---|---|
| `id` | BIGINT (PK, auto) | Internal sequence |
| `event_id` | VARCHAR (UNIQUE) | From Gateway, ensures idempotency |
| `account_id` | VARCHAR | |
| `type` | VARCHAR | `CREDIT` or `DEBIT` |
| `amount` | DECIMAL | |
| `currency` | VARCHAR | |
| `event_timestamp`| TIMESTAMP | |
| `metadata` | JSON / TEXT | |
| `created_at` | TIMESTAMP | When Account Service applied it |

### Account (Account Service — `accounts` table)

| Column | Type | Notes |
|---|---|---|
| `account_id` | VARCHAR (PK) | |
| `balance` | DECIMAL | Computed: sum(CREDITs) − sum(DEBITs) |

---

## API Contracts

### Event Gateway — `POST /events`

**Request:**
```json
{
  "eventId": "evt-001",
  "accountId": "acct-123",
  "type": "CREDIT",
  "amount": 150.00,
  "currency": "USD",
  "eventTimestamp": "2026-05-15T14:02:11Z",
  "metadata": { "source": "mainframe-batch", "batchId": "B-9042" }
}
```

**Responses:**
| Status | Condition |
|---|---|
| `201 Created` | New event accepted |
| `409 Conflict` | Duplicate `eventId` (returns original event body) |
| `400 Bad Request` | Validation failure (missing fields, bad types, negative amount) |
| `503 Service Unavailable` | Account Service is down (circuit breaker open) |

### Event Gateway — `GET /events/{id}`

**Response:** `200 OK` with event body, or `404 Not Found`.

### Event Gateway — `GET /events?account={accountId}`

**Response:** `200 OK` with array of events sorted by `eventTimestamp` ASC. Works from Gateway's local data.

### Event Gateway — `GET /health`

**Response:**
```json
{
  "status": "UP",
  "service": "event-gateway",
  "database": "UP",
  "accountService": "UP"
}
```

### Account Service — `POST /accounts/{accountId}/transactions`

**Request body:** Event fields (`eventId`, `type`, `amount`, `currency`, `eventTimestamp`, `metadata`).

**Responses:**
| Status | Condition |
|---|---|
| `201 Created` | Transaction applied |
| `409 Conflict` | Duplicate `eventId` |
| `400 Bad Request` | Validation failure |

### Account Service — `GET /accounts/{accountId}/balance`

**Response:**
```json
{
  "accountId": "acct-123",
  "balance": 1500.00,
  "currency": "USD"
}
```

### Account Service — `GET /accounts/{accountId}`

**Response:** Account details + recent transactions.

### Account Service — `GET /health`

**Response:**
```json
{
  "status": "UP",
  "service": "account-service",
  "database": "UP"
}
```

---

## Implementation Plan

### 1. Core Functionality

- **Idempotency**: On `POST /events`, Gateway checks if `eventId` exists in its local `events` table. If found, returns `409 Conflict` with the existing event body. On forwarding to Account Service, Account Service also checks `event_id` uniqueness in its `transactions` table.
- **Out-of-order tolerance**: Events are stored as received (by wall-clock time). *Listing* queries always `ORDER BY event_timestamp ASC`. Balance is computed by summing all CREDITs and DEBITs regardless of order — addition is commutative.
- **Balance**: `balance = SUM(CREDIT amount) - SUM(DEBIT amount)`.
- **Validation**: Jakarta `@Valid` annotations on the request DTO. Custom validator for event type enum. Return `400` with structured error body.

### 2. Service Separation

- Two Spring Boot applications in a Maven multi-module project (or separate projects).
- Each has its own `application.yml` with distinct port, datasource, and service name.
- No shared DB — H2 runs in-memory per JVM.

### 3. Distributed Tracing (OpenTelemetry)

- **Gateway**: OTel SDK creates a span on each incoming request. Injects `traceparent` header into the HTTP call to Account Service using `RestClient` interceptor or `WebClient` filter.
- **Account Service**: OTel SDK extracts `traceparent` from incoming request headers, continues the trace.
- Both services log `trace_id` and `span_id` in every log line.
- **Structured JSON logging**: `logstash-logback-encoder` configured to output JSON with `mdc` fields (trace ID, span ID, service name).

### 4. Observability

- **Structured logging**:
  - JSON layout with fields: `@timestamp`, `level`, `service`, `trace_id`, `span_id`, `message`, `logger`, `thread`.
  - MDC populated by OTel instrumentation.
- **Health checks**: Spring Boot Actuator `/actuator/health` exposed at `/health` with custom `HealthIndicator` for database connectivity and (Gateway) Account Service connectivity.
- **Custom metrics** via Micrometer:
  - `event.gateway.requests.total` — counter tagged by endpoint and status.
  - `event.gateway.request.duration` — timer/latency histogram.
  - `event.gateway.circuit.breaker.state` — gauge tracking circuit breaker state.

### 5. Resiliency (Circuit Breaker with Resilience4j)

**Choice: Circuit Breaker**

**Rationale:**
- The Gateway's `POST /events` critically depends on Account Service.
- Circuit breaker prevents cascading failures: if Account Service is unhealthy, the Gateway stops calling it immediately and returns `503`.
- Resilience4j circuit breaker supports configurable thresholds, half-open state for recovery, and sliding window statistics.
- Configuration:
  - `slidingWindowSize = 10`
  - `minimumNumberOfCalls = 5`
  - `failureRateThreshold = 50`
  - `waitDurationInOpenState = 10s`
  - `permittedNumberOfCallsInHalfOpenState = 3`

**Fallback behavior:**
- `POST /events` → `503 Service Unavailable` with message "Account Service is currently unavailable."
- `GET /events/{id}` and `GET /events?account=...` → unaffected, served from Gateway's local DB.

### 6. Graceful Degradation

Already described above — read endpoints use Gateway's local data only; write endpoint degrades to `503` when Account Service is down.

### 7. Docker Compose

```yaml
services:
  event-gateway:
    build: ./event-gateway
    ports:
      - "8080:8080"
    environment:
      - ACCOUNT_SERVICE_URL=http://account-service:8081
      - OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-collector:4318
  account-service:
    build: ./account-service
    ports:
      - "8081:8081"
    environment:
      - OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-collector:4318
```

### 8. Automated Tests

| Test Category | Scope | Tools |
|---|---|---|
| Unit tests | Service layer logic, validation, idempotency | JUnit 5 + Mockito |
| Resilience tests | Circuit breaker opens on Account Service failure | WireMock + Resilience4j test |
| Trace propagation | Verify `traceparent` header flows correctly | MockMvc/MockRestServiceServer |
| Integration | Full Gateway → Account Service flow | Spring Boot `@SpringBootTest` + TestRestTemplate |
| Balance correctness | Out-of-order events compute correct balance | Unit test with shuffled event list |

**Test commands:**
```bash
mvn test              # unit + resilience + trace tests
mvn verify            # includes integration tests if present
```

### 9. Project Structure

```
event-ledger/
├── event-gateway/
│   ├── src/main/java/com/schwab/eventgateway/
│   │   ├── controller/      # REST controllers
│   │   ├── service/          # Business logic + AccountServiceClient
│   │   ├── repository/       # JPA repositories
│   │   ├── model/            # Entities, DTOs
│   │   ├── config/           # Resilience4j, OTel, Jackson config
│   │   └── exception/        # Global exception handler
│   ├── src/test/java/.../
│   └── pom.xml
├── account-service/
│   ├── src/main/java/com/schwab/accountservice/
│   │   ├── controller/
│   │   ├── service/
│   │   ├── repository/
│   │   ├── model/
│   │   └── config/
│   ├── src/test/java/.../
│   └── pom.xml
├── docker-compose.yml
├── README.md
└── .gitignore
```

---

## Bonus Opportunities (If Time Permits)

1. **OpenTelemetry Collector + Jaeger** — Add `otel-collector` and `jaeger` to Docker Compose for trace visualization.
2. **Prometheus metrics endpoint** — Spring Boot Actuator exposes `/actuator/prometheus`; add `prometheus` and `grafana` to Docker Compose.
3. **Retry with exponential backoff + jitter** — Add Resilience4j `Retry` on top of circuit breaker.
4. **Rate limiting** — Resilience4j `RateLimiter` on `POST /events`.
5. **Contract tests** — Pact between Gateway and Account Service.
6. **Async fallback** — Queue events to an in-memory buffer when Account Service is down; replay on recovery.

---

## README.md Outline

```markdown
# Event Ledger

## Architecture
Brief description of the two services, communication pattern, and data isolation.

## Prerequisites
- Java 21
- Maven 3.9+
- Docker & Docker Compose (optional)

## Quick Start (Docker Compose)
```bash
docker compose up --build
```

## Manual Start
```bash
# Terminal 1
cd account-service && mvn spring-boot:run

# Terminal 2
cd event-gateway && mvn spring-boot:run
```

## Running Tests
```bash
mvn test
```

## Resiliency Pattern
**Circuit Breaker** — Rationale: ...

## API Examples
curl commands for each endpoint.
```

---

## Key Design Decisions Summary

| Decision | Choice | Why |
|---|---|---|
| DB per service | H2 in-memory | Meets spec, no external dependencies |
| Resilience pattern | Circuit Breaker | Best for preventing cascading failures on a critical dependency |
| Tracing | OpenTelemetry W3C Trace Context | Vendor-neutral, preferred per spec |
| Logging | JSON via logstash-logback-encoder | Structured, parseable, integrates with OTel MDC |
| Validation | Jakarta Bean Validation | Declarative, standard in Spring Boot |
| Build tool | Maven | Stable, widely used in enterprise Java |
| Java version | 21 | LTS with modern features (records, virtual threads) |
