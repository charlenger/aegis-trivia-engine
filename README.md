# Aegis Trivia Engine

**Reference Architecture:** Scale-to-Zero, Zero-Trust Gamified Assessment & Spaced-Repetition Engine.

Aegis Trivia Engine is a personal full-stack engineering pet project built to explore and refine modern cloud-native, application security, and AI-integration patterns end-to-end—spanning a Zero-Trust Java 25 / Spring Boot 3 modular monolith, a TypeScript PWA client (with semi-offline browser caching), event-driven CQRS projections, automated DevSecOps pipelines, and scale-to-zero GCP infrastructure provisioned with Terraform. Designed as an on-the-fly study buddy and certification tester with shareable quiz challenge codes, its cloud backend persists generated quizzes for replay and asynchronous challenges (allowing challengers to play without an LLM key), enforces verifiable timed assessments (Redis TTL), computes lifeline-adjusted scores and per-quiz leaderboards, and manages cross-device spaced-repetition telemetry (PostgreSQL) while keeping LLM generation strictly client-side (BYOK).

## Architecture Overview (C4 Container Diagram)

The system enforces a strict trust boundary between the untrusted client/generation plane (**BYOK Web PWA & Companion Android App**) and the server-authoritative validation, identity, and event-driven read-model plane (**Zero-Trust Backend**):

```mermaid
C4Container
    title Container Diagram - Aegis Trivia Engine

    Person(player, "Player / Challenger", "Generates quizzes via BYOK Gemini, replays saved quizzes, or joins challenges via Share Code (no API key needed)")

    System_Boundary(aegis, "Aegis Trivia Engine") {
        Container(web, "Web App / PWA", "TypeScript / Vite / IndexedDB", "Interactive quiz UI, semi-offline cached replay, sessionStorage-isolated BYOK LLM calls")
        Container(android, "Companion Android App (Phase 5)", "Capacitor / SQLite", "Reuses Web UI; adds offline SQLite decks and optional on-device Gemini Nano")
        Container(cdn, "Static Hosting & Object Storage", "GCP Cloud Storage + CDN", "Serves compiled PWA static assets over HTTPS with strict CSP headers")
        Container(api, "Core Game & Security API", "Java 25 / Spring Boot 3 (Spring Modulith)", "Modular monolith (quiz, gameplay, leaderboard, stats); OAuth2 Resource Server, server-side answer stripping, scoring, and Transactional Outbox")
        ContainerDb(db, "Primary Database", "PostgreSQL (Supabase)", "Stores immutable quizzes, per-option explanations, verified/unverified attempts, outbox events, and spaced-repetition state")
        ContainerDb(cache, "Ephemeral State & Projections", "Redis (Upstash)", "Enforces strict answer TTL timers, atomic GETDEL anti-replay, lifeline flags, rate limits, and fast leaderboard projections")
        ContainerQueue(bus, "Async Event Bus", "RabbitMQ (Local) / GCP Pub/Sub (Cloud)", "Choreography backbone carrying QuizAttemptCompletedEvent with idempotent consumers and DLQ")
    }

    System_Ext(idp, "Managed OIDC/JWT IdP", "Supabase Auth", "Handles user IAM, authentication, and JWKS token signing")
    System_Ext(gemini, "Google Gemini API", "External LLM", "Generates structured quiz JSON (questions, explanations, hints) using the creator's BYOK key")

    Rel(player, web, "Plays online / semi-offline", "HTTPS")
    Rel(player, android, "Plays online / offline (Phase 5)", "Native")
    Rel(web, cdn, "Loads static PWA bundle", "HTTPS")
    Rel(web, idp, "Authenticates & obtains JWT", "HTTPS / OIDC")
    Rel(web, gemini, "Generates quiz JSON (Creator BYOK)", "HTTPS / JSON")
    Rel(web, api, "Saves quizzes, starts timed rounds, submits answers", "HTTPS / REST + Bearer JWT + roundToken")
    Rel(android, api, "Syncs verified & unverified_practice attempts", "HTTPS / REST + Bearer JWT")
    Rel(api, idp, "Verifies JWT signatures", "HTTPS / JWKS")
    Rel(api, cache, "Manages TTL timers, GETDEL, rate limits & leaderboard ZSETs", "TCP / TLS Redis")
    Rel(api, db, "Persists quizzes, attempts, outbox & SM-2 telemetry", "TCP / TLS SQL")
    Rel(api, bus, "Publishes & consumes domain events (CQRS choreography)", "AMQP / PubSub")
```

## Quick Start — Demo 1 Walking Skeleton (Zero Docker Required)

Run the contract-driven **React + Tailwind** frontend against the live **Java 25 / Spring Boot 3** modular monolith (`demo` in-memory profile, pre-seeded with shareable quizzes `AEGIS-ZT42` and `AEGIS-JV25`):

```bash
# Terminal 1 — Backend API (http://127.0.0.1:8080, Swagger UI at /swagger-ui.html)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo

# Terminal 2 — React Frontend (http://127.0.0.1:5173)
cd client
npm install
npm run dev
```

Verify both sides against the shared OpenAPI contract ([`docs/api/openapi.yaml`](docs/api/openapi.yaml)):
- **Backend contract & modularity tests:** `cd backend && ./mvnw test`
- **Frontend type-check & OpenAPI codegen build:** `cd client && npm run build`

## Documentation & Roadmap

- [OpenAPI 3.0 Contract (`docs/api/openapi.yaml`)](docs/api/openapi.yaml)
- [Domain & API Specification](docs/domain-spec.md)
- [Engineering Roadmap](ROADMAP.md)
- [ADR-001: Hybrid BYOK AI & Scale-to-Zero Cloud Architecture](docs/adr/001-hybrid-ai-scale-to-zero-architecture.md)
- [ADR-002: Zero-Trust State Validation & Threat Model](docs/adr/002-zero-trust-state-validation-threat-model.md)
- [ADR-003: Backend Runtime Selection — Java 21 & Spring Boot 3](docs/adr/003-backend-runtime-java-spring-boot.md) *(Superseded by ADR-006)*
- [ADR-004: API Versioning, OIDC/JWT IAM & Request Integrity Model](docs/adr/004-api-versioning-session-identity-and-request-integrity.md)
- [ADR-005: Modular Monolith, Event-Driven CQRS & Local Kubernetes Lab](docs/adr/005-modular-monolith-event-driven-cqrs-and-local-k8s.md)
- [ADR-006: Upgrade Backend Runtime to Java 25 LTS](docs/adr/006-upgrade-backend-runtime-to-java-25-lts.md)
