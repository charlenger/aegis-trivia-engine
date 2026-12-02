# ADR-005: Modular Monolith, Event-Driven CQRS Choreography & Local Kubernetes Lab

* **Status:** Accepted
* **Date:** 2026-12-02
* **Context:** Following functional domain discovery ([`docs/domain-spec.md`](../domain-spec.md)), Aegis spans distinct bounded concerns—Quiz persistence & sharing, Server-Authoritative timed gameplay, Per-Quiz Leaderboards, and Personal/Spaced-Repetition analytics—while also targeting portable container deployment, IaC, and near-€0/month idle cloud costs (ADR-001). Splitting into multiple independent Spring Boot microservices upfront would multiply JVM memory consumption, Cloud Run cold starts, and operational overhead without an organizational scaling driver. Meanwhile, while core writes require strict ACID consistency, read-side projections (leaderboards and study statistics) naturally tolerate eventual consistency and benefit from decoupled asynchronous event choreography.

## Decision

1. **Modular Monolith First (Spring Modulith):**
   - Implement `/backend` as a single deployable Java 21 / Spring Boot 3 service organized into strictly encapsulated domain modules (`quiz`, `gameplay`, `leaderboard`, `stats`) verified at build time by **Spring Modulith** (`ApplicationModules.verify()`).
   - Cross-module collaboration occurs exclusively through published domain events and explicit public module APIs, preserving a clean extraction seam if any module (e.g., `leaderboard` or `stats`) is later split into an independent microservice.

2. **Lightweight CQRS + Event-Driven Choreography with Transactional Outbox:**
   - **Command / Write Plane (Strongly Consistent):** Quiz creation, Redis TTL timers, atomic `GETDEL` answer validation, lifeline consumption, and `QuestionAttempt` persistence execute synchronously with ACID guarantees.
   - **Query / Read Plane (Eventually Consistent Choreography):** Upon completing a `QuizAttempt`, the `gameplay` module writes a `QuizAttemptCompletedEvent` atomically inside the same PostgreSQL transaction using the **Transactional Outbox Pattern** (eliminating the dual-write failure mode).
   - **Pluggable Event Backbone (Single Broker — Never Dual Brokers):** Publish events through a clean `DomainEventPublisher` port backed by **RabbitMQ** in local Docker Compose (lightweight, native DLQ support) and **GCP Pub/Sub** (true scale-to-zero serverless messaging) or PostgreSQL Outbox on Cloud Run.
   - Independent, **idempotent** consumers (deduplicated by `eventId`, with retry backoff and **Dead-Letter Queue / DLQ** routing) asynchronously update:
     - **Per-Quiz Leaderboard projections** (first blind verified runs, e.g., denormalized read table / Redis Sorted Set).
     - **Personal Statistics & SM-2 Spaced-Repetition schedules**.

3. **Object Storage & Local Kubernetes Portability Lab:**
   - Use **GCP Cloud Storage + CDN** for static `/client` PWA asset hosting and encrypted Terraform remote state (quiz content stays in PostgreSQL JSONB).
   - Maintain **Docker Compose** for fast local development and **GCP Cloud Run** (via Terraform) for €0-idle live hosting, while adding an optional **`/infra/k8s` local Kubernetes lab** (targeting `kind` / `k3d` on Docker Desktop) with standard `Deployment`, `Service`, `ConfigMap`, `HPA`, and Actuator probe manifests to validate Kubernetes portability locally without paying for managed GKE control-plane costs.

## Consequences

* **Positive:** Single JVM keeps local dev snappy and Cloud Run cold starts/memory bounded; enforces strict bounded-context discipline without distributed-monolith pain; delivers genuine, justified Event-Driven Choreography + CQRS where eventual consistency fits; guarantees delivery reliability via Outbox + idempotency + DLQ; enables local Kubernetes practice at €0 cloud cost.
* **Negative:** Introduces minor read-after-write lag (~50–200ms) on leaderboard and personal stats updates after quiz completion (acceptable UX; mitigated by returning the player's own attempt summary immediately in the final answer HTTP response) and requires maintaining a lightweight local RabbitMQ container in `docker-compose.yml`.
