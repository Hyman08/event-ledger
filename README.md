# Event Ledger

A distributed **Event Ledger** system composed of two independent microservices that process financial transaction events with idempotency, out-of-order tolerance, distributed tracing, resiliency, and observability.

---

## Architecture

```
                         ┌──────────────────────────────┐
                         │     Event Gateway API         │
                         │   (port 8080, Spring Boot)    │
                         │   - REST endpoints            │
                         │   - Idempotency store (H2)    │
                         │   - Circuit Breaker           │
                         │   - Trace propagation         │
                         └──────────┬───────────────────┘
                                    │ REST + trace_id header
                                    ▼
                         ┌──────────────────────────────┐
                         │     Account Service           │
                         │   (port 8081, Spring Boot)    │
                         │   - Account balances          │
                         │   - Transaction history (H2)  │
                         │   - Trace context extraction  │
                         └──────────────────────────────┘
```

- **Event Gateway** (public-facing): Handles client requests, validates input, enforces idempotency, stores events, and calls Account Service.
- **Account Service** (internal): Manages account state, balances, and transaction history. Only called by the Gateway.

Each service has its **own H2 in-memory database** — no shared state.

---

## Prerequisites

- **Java 21** (JDK)
- **Maven 3.9+**
- **Docker & Docker Compose** (optional, for containerized run)

---

## Quick Start (Docker Compose)

```bash
# Build and start both services
docker compose up --build

# Event Gateway: http://localhost:8080
# Account Service: http://localhost:8081
```

## Manual Start

```bash
# Terminal 1 — Account Service
cd account-service
mvn clean package -DskipTests
java -jar target/account-service-1.0.0.jar

# Terminal 2 — Event Gateway
cd event-gateway
mvn clean package -DskipTests
java -jar target/event-gateway-1.0.0.jar
```

Or using Spring Boot Maven plugin:

```bash
# Terminal 1
cd account-service && mvn spring-boot:run

# Terminal 2
cd event-gateway && mvn spring-boot:run
```

---

## Running Tests

```bash
# From the root directory, run all tests
mvn clean test

# Run tests for a specific module
mvn -pl event-gateway test
mvn -pl account-service test
```

Tests cover:
- **Core functionality**: Idempotency, out-of-order event ordering, balance computation, validation
- **Resiliency**: Account Service failure handling, circuit breaker fallback
- **Trace propagation**: Trace ID flow via HTTP headers
- **Integration**: Full Gateway → Account Service flow

---

## API Reference

### Event Gateway (`http://localhost:8080`)

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/events` | Submit a transaction event |
| `GET` | `/events/{id}` | Retrieve a single event |
| `GET` | `/events?account={accountId}` | List events for an account (chronological) |
| `GET` | `/health` | Health check |

#### `POST /events`

```json
{
  "eventId": "evt-001",
  "accountId": "acct-123",
  "type": "CREDIT",
  "amount": 150.00,
  "currency": "USD",
  "eventTimestamp": "2026-05-15T14:02:11Z",
  "metadata": "{\"source\":\"mainframe-batch\"}"
}
```

**Responses:**
- `201 Created` — Event accepted
- `409 Conflict` — Duplicate eventId (returns original event)
- `400 Bad Request` — Validation error
- `503 Service Unavailable` — Account Service is down

### Account Service (`http://localhost:8081`)

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/accounts/{accountId}/transactions` | Apply a transaction |
| `GET` | `/accounts/{accountId}/balance` | Get current balance |
| `GET` | `/accounts/{accountId}` | Get account details + recent transactions |
| `GET` | `/health` | Health check |

---

## Resiliency Pattern: Circuit Breaker

**Choice:** Circuit Breaker (Resilience4j)

**Rationale:**
- The Gateway's `POST /events` critically depends on the Account Service.
- If the Account Service is repeatedly failing, the circuit breaker opens and the Gateway immediately returns `503 Service Unavailable` — preventing cascading failures and thread pool exhaustion.
- Resilience4j is lightweight, natively integrated with Spring Boot, and provides configurable sliding window statistics.

**Configuration:**
- Sliding window: 10 calls
- Failure threshold: 50%
- Open state duration: 10 seconds
- Half-open test calls: 3

**Degradation behavior:**
- `POST /events` → Returns `503` when Account Service is down
- `GET /events/{id}` and `GET /events?account=` → Still work (use Gateway's local database)
- Balance queries → Return error indicating Account Service is unreachable

---

## Observability

- **Structured JSON logging** via Logstash Logback Encoder — includes trace_id, service name, timestamp, level
- **Health endpoints** on both services with database connectivity checks
- **Custom Micrometer metrics**: Request duration timers, request count counters
- **Trace propagation**: `trace_id` header flows from Gateway → Account Service and is logged by both services

---

## Project Structure

```
event-ledger/
├── pom.xml                          # Parent Maven POM
├── docker-compose.yml               # Docker Compose configuration
├── README.md
├── .gitignore
├── event-gateway/                   # Event Gateway API (port 8080)
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/java/com/schwab/eventgateway/
│       ├── EventGatewayApplication.java
│       ├── controller/
│       │   ├── EventController.java
│       │   └── HealthController.java
│       ├── service/
│       │   ├── EventService.java
│       │   └── AccountServiceClient.java
│       ├── repository/
│       │   └── EventRepository.java
│       ├── model/
│       │   ├── Event.java
│       │   ├── EventRequest.java
│       │   ├── EventResponse.java
│       │   └── AccountTransactionRequest.java
│       ├── config/
│       │   ├── Resilience4jConfig.java
│       │   ├── TraceFilter.java
│       │   └── ObservabilityConfig.java
│       └── exception/
│           ├── DuplicateEventException.java
│           ├── AccountServiceUnavailableException.java
│           └── GlobalExceptionHandler.java
├── account-service/                 # Account Service (port 8081)
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/java/com/schwab/accountservice/
│       ├── AccountServiceApplication.java
│       ├── controller/
│       │   ├── AccountController.java
│       │   └── HealthController.java
│       ├── service/
│       │   └── AccountService.java
│       ├── repository/
│       │   ├── AccountRepository.java
│       │   └── TransactionRepository.java
│       ├── model/
│       │   ├── Account.java
│       │   ├── Transaction.java
│       │   ├── TransactionRequest.java
│       │   ├── BalanceResponse.java
│       │   └── AccountResponse.java
│       ├── config/
│       │   ├── TraceFilter.java
│       │   └── ObservabilityConfig.java
│       └── exception/
│           ├── DuplicateEventException.java
│           └── GlobalExceptionHandler.java
```

---

## Key Design Decisions

| Decision | Choice | Rationale |
|---|---|---|
| Language | Java 21 | Latest LTS, records, pattern matching |
| Framework | Spring Boot 3.4 | Production-grade, auto-config |
| Database | H2 (per service) | In-memory, no external deps |
| Resilience | Circuit Breaker | Prevents cascading failures |
| Tracing | W3C trace_id header | Simple, propagatable |
| Logging | JSON (Logstash) | Structured, parseable |
| Tests | JUnit 5 + Mockito + WireMock | Standard, comprehensive |
