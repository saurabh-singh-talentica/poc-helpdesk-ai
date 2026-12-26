# HelpDesk AI (poc-helpdesk-ai) — Redis Cache Design

> **Scope:** Implemented Redis caching layer (Spring Cache + Spring Data Redis + Micrometer metrics) as of commit `bb64d82`.  
> **Note:** Sections 1–5 document what is **currently implemented**. Section 6 covers **future recommendations** that are not yet implemented.

---

## 1. Overview & How Redis Helps This Project

HelpDesk AI uses **Redis** as a distributed, in-memory cache in front of PostgreSQL using the **Cache-Aside (Lazy Loading)** pattern.

### Why Redis helps this project

| Benefit | How it helps HelpDesk AI |
|---|---|
| **Lower read latency** | Repeated `GET /api/v1/tickets/{ticketId}` calls are served from memory in sub-milliseconds instead of querying PostgreSQL and mapping JPA entities every time. |
| **Reduced PostgreSQL load** | Read-heavy traffic (e.g., agents refreshing a ticket or dashboards polling ticket details) does not hit the primary database, leaving DB connections free for writes (`createTicket`, `assignTicket`, `updateTicketStatus`). |
| **Horizontal scalability** | Because Redis is external to the Spring Boot JVM (unlike a local `ConcurrentHashMap` or Caffeine cache), multiple application instances share the same cache and stay consistent when a ticket is evicted. |
| **Stampede protection** | Entries expire with a randomized TTL (120–150 seconds), preventing many keys from expiring at the exact same second and hammering PostgreSQL. |
| **Transactional consistency** | Cache writes and evictions are transaction-aware: Redis is updated only after the PostgreSQL transaction commits, preventing stale or rolled-back data from leaking into the cache. |
| **Built-in observability** | Custom Micrometer metrics expose cache hits, misses, and hit-rate percentage via Spring Boot Actuator so cache effectiveness can be monitored in production. |

---

## 2. Current Implementation Summary

### 2.1 Components Implemented

| File | Role |
|---|---|
| `docker-compose.yml` | Runs `redis:7.4-alpine` (`helpdesk-redis`) on `127.0.0.1:6379` with a `redis-cli ping` healthcheck. |
| `pom.xml` | Adds `spring-boot-starter-cache` and `spring-boot-starter-data-redis`. |
| `src/main/resources/application.yaml` | Configures Redis host/port (`REDIS_HOST`, `REDIS_PORT`), 2s timeouts, and exposes Actuator `health`, `info`, and `metrics` endpoints. |
| `src/main/java/com/helpdesk/ai/config/CacheNames.java` | Centralizes cache name constants (`TICKET_BY_ID = "ticketById"`). |
| `src/main/java/com/helpdesk/ai/config/RedisCacheConfig.java` | Enables Spring caching and builds the `RedisCacheManager` bean. |
| `src/main/java/com/helpdesk/ai/config/CacheMetricsConfig.java` | Registers custom Micrometer counters and a hit-rate gauge for `ticketById`. |
| `src/main/java/com/helpdesk/ai/service/impl/TicketServiceImpl.java` | Applies `@Cacheable` on `getTicketById` and `@CacheEvict` on `assignTicket` and `updateTicketStatus`. |

### 2.2 Cache Operations in `TicketServiceImpl`

| Method | Annotation | Cache Name | Key Expression | Behavior |
|---|---|---|---|---|
| `getTicketById(UUID ticketId)` | `@Cacheable` | `ticketById` | `#p0.toString()` | Returns cached `TicketResponse` on hit; queries PostgreSQL and caches result on miss. |
| `assignTicket(UUID ticketId, ...)` | `@CacheEvict` | `ticketById` | `#p0.toString()` | Deletes the cached ticket after the DB transaction commits. |
| `updateTicketStatus(UUID ticketId, ...)` | `@CacheEvict` | `ticketById` | `#p0.toString()` | Deletes the cached ticket after the DB transaction commits. |

---

## 3. Configuration Details & Design Decisions

### 3.1 Key Naming & Serialization
- **Prefix:** `helpdesk:` (configured via `.prefixCacheNameWith("helpdesk:")`).
- **Full Redis key format:** `helpdesk:ticketById::<ticket-uuid>`  
  Example: `helpdesk:ticketById::3fa85f64-5717-4562-b3fc-2c963f66afa6`
- **Key serializer:** `StringRedisSerializer` (plain human-readable UTF-8 strings).
- **Value serializer:** `JacksonJsonRedisSerializer<TicketResponse>` using Jackson 3 (`tools.jackson.databind.ObjectMapper`), storing `TicketResponse` as clean JSON rather than brittle Java binary serialization.

### 3.2 TTL with Jitter (120–150 seconds)
```java
.entryTtl((key, value) ->
        Duration.ofSeconds(120 + ThreadLocalRandom.current().nextInt(31))
)
```
Every entry lives between **120 and 150 seconds**. Adding 0–30 seconds of random jitter spreads out expirations so a burst of tickets loaded at the same time does not expire simultaneously (avoiding a **cache stampede** / thundering herd against PostgreSQL).

### 3.3 Safety & Ordering Guardrails
- **`.disableCachingNullValues()`** — Prevents `null` responses from being stored in Redis.
- **`.disableCreateOnMissingCache()`** — Fails fast if code references an undeclared cache name (prevents typos from silently creating unconfigured caches).
- **`.transactionAware()`** — Defers cache `PUT` and `EVICT` operations until the active Spring `@Transactional` commits. If a transaction rolls back, Redis is untouched.
- **`@EnableCaching(order = Ordered.HIGHEST_PRECEDENCE + 10)`** — Ensures the Spring Cache AOP proxy runs **outside** the `@Transactional` proxy so a cache hit skips opening a database transaction altogether.
- **`.enableStatistics()`** — Tracks hit/miss statistics on `RedisCache` for Micrometer.

---

## 4. Cache Flow Diagrams

### 4.1 Cache Miss (First Read)

When a ticket is requested for the first time (or after TTL expiry / eviction), Redis does not have the key. The Spring Cache Proxy invokes `TicketServiceImpl`, which queries PostgreSQL, stores the `TicketResponse` in Redis with a 120–150s TTL, and returns `200 OK`.

```mermaid
sequenceDiagram
    actor User
    participant TC as TicketController
    participant Proxy as Spring Cache Proxy
    participant Redis
    participant Svc as TicketServiceImpl
    participant DB as PostgreSQL

    User->>TC: GET ticket by UUID
    TC->>Proxy: getTicketById(ticketId)
    Proxy->>Redis: GET cache key (helpdesk:ticketById::<id>)
    Redis-->>Proxy: Key not found (Cache Miss)
    Proxy->>Svc: Execute service method
    Svc->>DB: SELECT ticket
    DB-->>Svc: Ticket data
    Svc-->>Proxy: TicketResponse
    Proxy->>Redis: Store response with TTL (120-150s)
    Proxy-->>TC: TicketResponse
    TC-->>User: 200 OK
```

### 4.2 Cache Hit (Subsequent Reads)

When the same ticket UUID is requested again while the key is still in Redis, the Spring Cache Proxy returns the cached `TicketResponse` directly. Neither `TicketServiceImpl` nor PostgreSQL is called.

```mermaid
sequenceDiagram
    actor User
    participant TC as TicketController
    participant Proxy as Spring Cache Proxy
    participant Redis

    User->>TC: GET same ticket UUID
    TC->>Proxy: getTicketById(ticketId)
    Proxy->>Redis: GET cache key (helpdesk:ticketById::<id>)
    Redis-->>Proxy: Cached TicketResponse (Cache Hit)
    Proxy-->>TC: TicketResponse
    TC-->>User: 200 OK
```

### 4.3 Cache Eviction on Update (Write-Through Invalidation)

When an agent updates a ticket's status (or reassigns it), `TicketService` updates PostgreSQL and writes the audit history inside a transaction. Because the cache manager is `transactionAware()`, Redis deletes the stale key **only after the database transaction commits**. The next `GET` experiences a cache miss, fetches the latest state from PostgreSQL, and repopulates Redis.

```mermaid
sequenceDiagram
    actor Agent
    participant Svc as TicketService
    participant DB as PostgreSQL
    participant Redis

    Agent->>Svc: PATCH ticket status (or assign agent)
    Svc->>DB: Update ticket and audit history
    DB-->>Svc: Transaction committed
    Svc->>Redis: Delete cached ticket (@CacheEvict)
    Svc-->>Agent: Updated TicketResponse

    Agent->>Svc: GET ticket
    Svc->>Redis: Check cached ticket
    Redis-->>Svc: Cache miss
    Svc->>DB: Fetch latest ticket
    DB-->>Svc: Updated ticket state
    Svc->>Redis: Cache latest response (TTL 120-150s)
    Svc-->>Agent: Latest TicketResponse
```

---

## 5. Observability, Metrics & Local Verification

### 5.1 Exposed Cache Metrics (`CacheMetricsConfig`)

Because `management.endpoints.web.exposure.include` exposes `metrics`, the following Micrometer meters are available at `/actuator/metrics`:

| Metric Name | Type | Tags | Description |
|---|---|---|---|
| `helpdesk.cache.lookups` | `FunctionCounter` | `cache=ticketById`, `result=hit` | Total number of ticket cache hits. |
| `helpdesk.cache.lookups` | `FunctionCounter` | `cache=ticketById`, `result=miss` | Total number of ticket cache misses. |
| `helpdesk.cache.hit.rate` | `Gauge` | `cache=ticketById` | Hit rate percentage: `(hits * 100.0) / (hits + misses)` (returns `0.0` when no lookups yet). |

### 5.2 Quick Verification Commands

**Check metrics via Actuator:**
```bash
curl http://localhost:8080/actuator/metrics/helpdesk.cache.lookups
curl http://localhost:8080/actuator/metrics/helpdesk.cache.hit.rate
```

**Inspect live keys and TTL in Redis:**
```bash
# List all helpdesk cache keys
docker exec -it helpdesk-redis redis-cli KEYS "helpdesk:*"

# View cached JSON for a specific ticket
docker exec -it helpdesk-redis redis-cli GET "helpdesk:ticketById::<ticket-uuid>"

# Check remaining TTL (in seconds)
docker exec -it helpdesk-redis redis-cli TTL "helpdesk:ticketById::<ticket-uuid>"
```

---

## 6. Future Opportunities with Redis (Not Yet Implemented)

> **Important:** None of the items below are implemented yet. They represent high-value ways Redis can evolve with HelpDesk AI in upcoming phases.

| # | Capability | How Redis Helps | Implementation Idea |
|---|---|---|---|
| 1 | **Graceful cache fallback (`CacheErrorHandler`)** | Today, if Redis goes down or times out (2s), cached endpoints may throw an exception instead of falling back to PostgreSQL. | Implement a custom `CacheErrorHandler` (via `CachingConfigurer`) that logs a `WARN` and lets requests fall back to PostgreSQL cleanly. |
| 2 | **Cache active support agents & customers** | `SupportAgent` and `Customer` records change rarely but are read on every ticket creation and assignment. | Add `CacheNames.SUPPORT_AGENT_BY_ID` and `CacheNames.CUSTOMER_BY_ID` in `RedisCacheConfig` with longer TTLs (e.g., 5–10 minutes) and `@CacheEvict` on agent updates. |
| 3 | **AI / LLM response & embedding caching** | LLM API calls (auto-triage, summarization, RAG answers) are slow and expensive. | Cache LLM outputs or query embeddings keyed by a hash of normalized ticket text (or semantic similarity) so identical/repeated prompts avoid redundant AI calls. |
| 4 | **API rate limiting** | Protects ticket creation and upcoming AI endpoints from abuse or runaway clients. | Use Redis atomic counters (`INCR` + `EXPIRE`) or sliding-window / token-bucket algorithms (e.g., Bucket4j + Redis) per customer or IP. |
| 5 | **Idempotency keys for `POST /api/v1/tickets`** | Prevents duplicate tickets when a client retries a timed-out `POST` request. | Accept an `Idempotency-Key` header, store the key and created `ticketId` in Redis with a short TTL (e.g., 24 hours), and return the original response on retry. |
| 6 | **Async event streaming (Redis Streams / Pub-Sub)** | Decouples ticket creation from slow AI auto-triage and notification workflows. | Publish a `ticket.created` event to a Redis Stream; background workers consume it to run AI classification, suggest KB articles, and notify agents in real time. |
| 7 | **Distributed locking** | Prevents duplicate work when multiple app instances run scheduled jobs or AI auto-assignment simultaneously. | Use Redis-based locks (e.g., ShedLock or Redisson) around background triage or SLA escalation jobs. |
| 8 | **Production Redis hardening** | Local Docker Redis has no auth, TLS, or eviction policy configured. | In production, enable authentication/TLS, set `maxmemory` with `allkeys-lru` eviction policy, and monitor memory fragmentation and eviction rate. |
