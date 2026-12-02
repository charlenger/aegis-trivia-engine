# Aegis Trivia Engine

**Reference Architecture:** Scale-to-Zero, Zero-Trust Gamified Assessment & Spaced-Repetition Engine.

Aegis Trivia Engine is a personal full-stack engineering pet project built to explore and refine modern cloud-native, application security, and AI-integration patterns end-to-end—spanning a Zero-Trust Java 21 / Spring Boot 3 backend, a TypeScript PWA client, automated DevSecOps pipelines, and scale-to-zero GCP infrastructure provisioned with Terraform. Designed as a single-player, asynchronous learning tool, its cloud backend enforces verifiable timed assessments (Redis TTL), cross-device spaced-repetition telemetry (PostgreSQL), and curated prompt governance while keeping LLM generation strictly client-side (BYOK).

## Architecture Overview (C4 Container Diagram)

The system enforces a strict separation between the content generation plane (**BYOK Client-Side**) and the state validation & security plane (**Zero-Trust Backend**):

```mermaid
C4Container
    title Container Diagram - Aegis Trivia Engine

    Person(player, "Player", "Plays trivia sessions and supplies their own Gemini API Key (BYOK)")

    System_Boundary(aegis, "Aegis Trivia Engine") {
        Container(client, "Web/Mobile Client", "TypeScript / PWA", "Handles UI, direct client-side LLM calls via user key, and payload signing")
        Container(api, "Core Game & Security API", "Java 21 / Spring Boot 3", "Validates answers, computes scores, enforces rate-limiting and anti-cheat rules")
        ContainerDb(db, "Primary Database", "PostgreSQL", "Stores game sessions, validated score history, and question hashes")
        ContainerDb(cache, "Ephemeral State & Rate Limit", "Redis", "Manages strict answer timers (TTL) and DDoS/abuse protection")
    }

    System_Ext(gemini, "Google Gemini API", "Generates dynamic trivia questions using the user's API Key")

    Rel(player, client, "Interacts with", "HTTPS")
    Rel(client, gemini, "Requests quiz generation (BYOK)", "HTTPS / JSON")
    Rel(client, api, "Submits session state & answers", "HTTPS / REST + HMAC")
    Rel(api, cache, "Verifies timer TTL & rate limits", "TCP / Redis")
    Rel(api, db, "Persists validated game state", "TCP / SQL")
```

## Documentation & Roadmap

- [Engineering Roadmap](ROADMAP.md)
- [ADR-001: Hybrid BYOK AI & Scale-to-Zero Cloud Architecture](docs/adr/001-hybrid-ai-scale-to-zero-architecture.md)
- [ADR-002: Zero-Trust State Validation & Threat Model](docs/adr/002-zero-trust-state-validation-threat-model.md)
- [ADR-003: Backend Runtime Selection — Java 21 & Spring Boot 3](docs/adr/003-backend-runtime-java-spring-boot.md)
- [ADR-004: API Versioning, Session Identity & Request Integrity Model](docs/adr/004-api-versioning-session-identity-and-request-integrity.md)

