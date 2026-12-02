# Aegis Trivia Engine — Engineering Roadmap

> **Product Scope:** Zero-Trust Gamified Assessment & Spaced-Repetition Engine (single-player, asynchronous, verifiable).
> **Delivery Model:** Strictly phase-gated execution. No phase begins until the preceding phase passes its verification gate.

## Current Snapshot

| Phase | Scope | Status | Primary Trust / Runtime Plane |
| :--- | :--- | :--- | :--- |
| **Phase 1** | Architecture Foundation & Local Runtime | **Completed** | Docs-as-Code, Local Docker Data Plane |
| **Phase 2** | Zero-Trust Backend & Verifiable Game Engine (`/backend`) | **In Progress** | Server-Authoritative API, Redis TTL, PostgreSQL |
| **Phase 3** | Hybrid BYOK Web Client / PWA & DevSecOps CI/CD (`/client`, `.github/workflows`) | Planned | Untrusted Client Plane, Browser Security, Shift-Left CI |
| **Phase 4** | Infrastructure as Code & Scale-to-Zero Cloud Deployment (`/infra/terraform`) | Planned | GCP Cloud Run, Supabase, Upstash, IAM/Secrets |
| **Phase 5** | Companion Android App & Offline On-Device AI (`/android`) | **Deferred (Gated)** | Capacitor Native Shell, Local SQLite, Gemini Nano |

```mermaid
flowchart LR
    P1["Phase 1: Architecture & Local Runtime (Completed)"]
    P2["Phase 2: Zero-Trust Backend (Next Up)"]
    P3["Phase 3: BYOK Web/PWA & DevSecOps CI/CD"]
    P4["Phase 4: Terraform IaC & Cloud Deploy"]
    Gate{"Core Cloud Platform Gate"}
    P5["Phase 5: Companion Android & Offline AI (/android)"]

    P1 --> P2 --> P3 --> P4 --> Gate --> P5
```

---

## Phase 1 — Architecture Foundation & Local Runtime *(Completed)*

Establish the monorepo boundaries, document core architectural and threat-model decisions as code, and bring up a reproducible local data plane.

### 1.1 Repository Governance & Monorepo Scaffold
- [x] Initialize Git repository with Apache 2.0 `LICENSE`
- [x] Scaffold domain-oriented monorepo directories (`backend/`, `client/`, `infra/terraform/`, `docs/adr/`, `.github/workflows/`) with `.gitkeep` placeholders
- [x] Add comprehensive multi-stack `.gitignore` covering secrets (`.env`, `*.pem`, `*.tfstate`), Python, Node/TypeScript, Terraform, and Docker overrides

### 1.2 Architecture Decision Records & Threat Modeling
- [x] Author [ADR-001: Hybrid BYOK AI & Scale-to-Zero Cloud Architecture](docs/adr/001-hybrid-ai-scale-to-zero-architecture.md)
- [x] Add C4 Container Diagram (Mermaid) to [README.md](README.md)
- [x] Author [ADR-002: Zero-Trust State Validation & Threat Model](docs/adr/002-zero-trust-state-validation-threat-model.md)
- [x] Author [ADR-003: Backend Runtime Selection — Java 21 & Spring Boot 3](docs/adr/003-backend-runtime-java-spring-boot.md)
- [x] Add ADR index links and verifiable-assessment / spaced-repetition framing to [README.md](README.md) and [ADR-001](docs/adr/001-hybrid-ai-scale-to-zero-architecture.md)
- [x] Link `ROADMAP.md` from [README.md](README.md)

### 1.3 Local Containerized Data Plane
- [x] Create `docker-compose.yml` in repository root with:
  - `postgres` (`postgres:16-alpine`, port `5432`, named persistent volume, `pg_isready` healthcheck)
  - `redis` (`redis:7-alpine`, port `6379`, `redis-cli ping` healthcheck, explicit memory/eviction policy)
- [x] Create `.env.example` documenting all required local database and Redis connection variables (with `.env` ignored by Git)
- [x] Boot local stack via `docker compose up -d` and verify healthy container state (`docker ps`, `docker compose logs`)
- [x] Commit and push Phase 1 foundation using Conventional Commits

### Phase 1 Exit Gate
- `git status` is clean on `main` and synced with `origin/main`.
- `README.md`, `ROADMAP.md`, `ADR-001`, and `ADR-002` render cleanly in Markdown/Mermaid.
- `docker compose up -d` starts both `postgres` and `redis` in `healthy` state with zero manual setup.

---

## Phase 2 — Zero-Trust Backend & Verifiable Game Engine (`/backend`) *(In Progress)*

Build the server-authoritative **Java 21 / Spring Boot 3** service that enforces question integrity, strict answer timers, rate limiting, scoring, and cross-device spaced-repetition telemetry without ever touching user LLM API keys.

### 2.1 Backend Project Bootstrap & Configuration *(Completed)*
- [x] Initialize Maven Spring Boot 3 project under `backend/` (`pom.xml`, `./mvnw` wrapper, Java 21 LTS, Virtual Threads enabled via `spring.threads.virtual.enabled=true`)
- [x] Implement strongly typed configuration (`@ConfigurationProperties` + `application.yml`) loading JDBC/Redis URLs, TTL limits, and CORS origins cleanly from environment variables
- [x] Expose Spring Boot Actuator liveness (`/actuator/health/liveness`) and readiness (`/actuator/health/readiness` checking PostgreSQL + Redis connectivity) probes
- [x] Author [ADR-004: API Versioning, Session Identity & Request Integrity Model](docs/adr/004-api-versioning-session-identity-and-request-integrity.md)

### 2.2 Strict Input Schemas & Anti-Injection Boundary (ADR-002 Control #2) *(Next Up)*
- [ ] Model inbound/outbound API contracts as immutable **Java Records** with **Jakarta Bean Validation** (`@Valid`, `@NotBlank`, `@Size`, `@Min`/`@Max`)
- [ ] Enforce fail-closed Jackson deserialization (`spring.jackson.deserialization.fail-on-unknown-properties=true`) to reject unexpected/spoofed JSON fields
- [ ] Implement canonical JSON normalization and centralized `@RestControllerAdvice` returning deterministic RFC 7807 `ProblemDetail` (`400`/`422`) error payloads for malformed LLM output

### 2.3 Ephemeral State Plane — Redis Timers & Abuse Protection (ADR-002 Control #1)
- [ ] Configure **Spring Data Redis** (Lettuce) client with explicit command timeouts and connection health checks
- [ ] Implement server-authoritative round start (`T0`) registration storing round state in Redis with strict **TTL** (`SET ... EX`)
- [ ] Enforce automatic rejection of late or replayed submissions once the Redis key expires or is atomically consumed (one-time answer consumption via `GETDEL` or Redis Lua script)
- [ ] Implement Redis-backed sliding-window / token-bucket rate limiting filter per session/IP returning `429 Too Many Requests` + `Retry-After`

### 2.4 Cryptographic Question Integrity & Semantic Deduplication
- [ ] Compute deterministic `SHA-256` digests (`java.security.MessageDigest`) over canonicalized question text + options upon round registration
- [ ] Store question hashes in PostgreSQL to detect duplicates within a session/user history and bind submitted answers to the exact registered question payload
- [ ] Prevent payload tampering between round initialization (`POST /api/v1/sessions/{sessionId}/rounds`) and answer submission (`POST /api/v1/rounds/{roundId}/answer`)

### 2.5 Persistent State Plane — PostgreSQL & Spaced-Repetition Telemetry
- [ ] Design relational schema (`learners`, `sessions`, `questions`, `round_attempts`, `spaced_repetition_cards`)
- [ ] Configure **Spring Data JPA** + **Flyway** versioned SQL migrations (`src/main/resources/db/migration/V1__init.sql`) with `ddl-auto=validate`
- [ ] Implement spaced-repetition scheduling domain logic (SM-2 interval, ease factor, `next_review_at`, mastery streak) persisted only from server-validated attempts
- [ ] Tag all backend-timed records with provenance (`attestation_tier = "verified"`) to keep future offline practice cleanly separated

### 2.6 Server-Authoritative Game Loop & Lifelines State Machine
- [ ] Implement `POST /api/v1/sessions` (create/resume learning session)
- [ ] Implement `POST /api/v1/sessions/{sessionId}/rounds` (validate LLM-generated question, compute `SHA-256`, write `T0` + TTL to Redis)
- [ ] Implement `POST /api/v1/rounds/{roundId}/lifelines/{type}` (`50:50` and `Expert`, enforcing per-session usage quotas server-side)
- [ ] Implement `POST /api/v1/rounds/{roundId}/answer` (verify active TTL, prevent replay, compute server-side score + streak, update spaced-repetition schedule, persist to PostgreSQL)
- [ ] Implement `GET /api/v1/learners/me/progress` (cross-device mastery summary and due review queue)

### 2.7 Verification Suite & Hardened Container Packaging
- [ ] Write unit tests (**JUnit 5** + AssertJ) for scoring logic, `SHA-256` canonicalization, Jakarta Validation rejections, and spaced-repetition math
- [ ] Write integration tests (**Spring Boot Test + Testcontainers** with real PostgreSQL and Redis containers) covering the full round lifecycle
- [ ] Write dedicated **security/anti-cheat tests**: expired TTL rejection, concurrent double-submit replay rejection, unknown-field score-spoofing rejection, rate-limit `429` enforcement, and oversized/prompt-injection payload rejection
- [ ] Create hardened multi-stage `backend/Dockerfile` (`eclipse-temurin:21-jdk-alpine` builder → `eclipse-temurin:21-jre-alpine` runtime, non-root user, layered JAR / AppCDS optimization, `-XX:MaxRAMPercentage`)
- [ ] Add `backend` service profile to `docker-compose.yml` for full local stack execution

### Phase 2 Exit Gate
- `./mvnw verify` passes 100% including unit, Testcontainers integration, and anti-cheat abuse test suites.
- OpenAPI spec (`/v3/api-docs` via `springdoc-openapi`) accurately documents every schema and error contract.
- Backend container builds cleanly, runs as non-root on `jre-alpine`, and passes `/actuator/health/readiness` against local PostgreSQL and Redis.

---

## Phase 3 — Hybrid BYOK Web Client / PWA & DevSecOps CI/CD (`/client` & `.github/workflows`) *(Planned)*

Build the untrusted client plane (TypeScript Web App / PWA) with strict API-key isolation and automate shift-left security scanning and path-based CI/CD across the monorepo.

### 3.1 TypeScript Web App / PWA Scaffold
- [ ] Initialize TypeScript + Vite web application inside `/client` with strict `tsconfig.json`
- [ ] Add PWA manifest and basic service worker shell for responsive desktop and mobile browser usage
- [ ] Implement typed API client module matching the backend OpenAPI contract

### 3.2 Client-Side BYOK Gemini Plane (ADR-001 & ADR-002 Control #3)
- [ ] Build BYOK key setup UI storing the Gemini API key **exclusively** in `sessionStorage` (cleared automatically on tab close; explicit "Clear Key" control)
- [ ] Verify via code and automated tests that the Gemini API key is never included in Aegis backend requests, URLs, `localStorage`, or console logs
- [ ] Implement direct client-to-Gemini structured JSON quiz generation using strict response schemas and curated prompt templates (governance controls)
- [ ] Add a static/mock Demo Mode so reviewers can exercise the full Zero-Trust backend loop without supplying an API key

### 3.3 Assessment Gameplay & Spaced-Repetition UI
- [ ] Implement topic selection, difficulty controls, and round initialization flow (Gemini generation → backend `T0` handshake → question render)
- [ ] Display client-side countdown synced to backend TTL (purely UX; server remains authoritative)
- [ ] Wire lifelines (`50:50`, `Expert`), verified score feedback, and cross-device spaced-repetition progress dashboard

### 3.4 Browser & Transport Security Hardening
- [ ] Configure strict backend CORS allowlists (explicit origins, methods, and headers — no wildcard `*` in production)
- [ ] Define **Content Security Policy (CSP)** headers restricting `connect-src` exclusively to the Aegis API origin and Google Gemini API endpoint (`generativelanguage.googleapis.com`) to mitigate XSS key exfiltration
- [ ] Add standard security headers (`Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `X-Frame-Options`)

### 3.5 Path-Based DevSecOps CI/CD Pipelines (`.github/workflows`)
- [ ] Create `.github/workflows/backend-ci.yml` triggered strictly on `paths: ['backend/**']`:
  - Formatting & static analysis (`Spotless` / `Checkstyle`) + Java SAST (`SpotBugs` + FindSecBugs / Semgrep)
  - Unit & Testcontainers integration tests (`./mvnw verify`)
  - Dependency SCA auditing (**OWASP Dependency-Check** / Trivy FS)
  - Docker image build + vulnerability scanning (`Trivy` failing on `HIGH`/`CRITICAL` CVEs)
- [ ] Create `.github/workflows/client-ci.yml` triggered strictly on `paths: ['client/**']`:
  - TypeScript type-check (`tsc --noEmit`), linting, unit tests, production build
  - Node SCA (`npm audit` / `pnpm audit`)
- [ ] Create `.github/workflows/infra-ci.yml` triggered strictly on `paths: ['infra/terraform/**']`:
  - `terraform fmt -check`, `terraform validate`, and IaC security scanning (`Trivy config` / `checkov`)
- [ ] Add repository-wide secret scanning (`gitleaks`) on every push and Pull Request

### Phase 3 Exit Gate
- Full end-to-end local playtest works in browser (both BYOK Gemini mode and Demo mode) with network tab confirming key isolation.
- All GitHub Actions workflows trigger selectively by path and pass cleanly with zero unaddressed high/critical security findings.

---

## Phase 4 — Infrastructure as Code & Scale-to-Zero Cloud Deployment (`/infra/terraform`) *(Planned)*

Provision the entire cloud architecture declaratively via Terraform with least-privilege IAM, zero-secret-in-code hygiene, and near-zero idle operating cost.

### 4.1 Terraform Foundations, Remote State & IAM
- [ ] Configure Terraform version pinning, Google Cloud provider, and remote state backend (GCS bucket with versioning and encryption)
- [ ] Author ADR-005 documenting Cloud Run scale-to-zero configuration, IAM least-privilege boundaries, and CI/CD Workload Identity Federation (keyless OIDC from GitHub Actions)
- [ ] Provision dedicated least-privilege runtime service account for Cloud Run (zero primitive `Owner`/`Editor` roles)
- [ ] Create `infra/terraform/terraform.tfvars.example` keeping real environment configs outside Git

### 4.2 Managed Data Plane & Secret Manager
- [ ] Provision/wire managed PostgreSQL (Supabase) with TLS enforced (`sslmode=require`)
- [ ] Provision/wire serverless Redis (Upstash) with TLS enforced (`rediss://`)
- [ ] Store database credentials, Redis URLs, and signing keys in **GCP Secret Manager** and inject them into Cloud Run via secret references (never plaintext env vars in Terraform state or Git)

### 4.3 Scale-to-Zero Compute & Frontend Hosting
- [ ] Define GCP Artifact Registry repository for backend container images
- [ ] Define **GCP Cloud Run** service (`min_instances = 0`, bounded `max_instances`, explicit CPU/memory limits, startup/liveness probes pointing to `/actuator/health/readiness` and `/actuator/health/liveness`)
- [ ] Deploy static `/client` PWA bundle to HTTPS-enabled hosting (Cloud Storage + CDN / Firebase Hosting / Cloud Run static) with production CSP and CORS headers wired to the live backend URL
- [ ] Run `terraform init`, `terraform fmt`, `terraform validate`, `terraform plan` (reviewed line by line), and `terraform apply`

### 4.4 Observability, Cost Guardrails & Production Verification
- [ ] Emit structured JSON logs from Spring Boot (SLF4J + Logback / Spring Boot structured logging, correlating request IDs, rejection reasons, rate-limit hits — never logging PII or API keys)
- [ ] Configure GCP billing budget alerts to enforce the near-€0/month scale-to-zero budget constraint
- [ ] Wire automated deployment jobs in GitHub Actions (using keyless OIDC) upon merge to `main`
- [ ] Execute live end-to-end smoke test against the public HTTPS URL (playthrough, TTL expiration check, CSP/CORS verification, scale-to-zero idle verification)

### Phase 4 Exit Gate (Core Cloud Platform Complete)
- Public live HTTPS URL works end-to-end across desktop and mobile browsers.
- Entire cloud footprint is reproducible from `infra/terraform/` with zero ClickOps drift.
- Idle cost stays near €0/month with verified budget alerts and clean DevSecOps CI/CD history.

---

## Phase 5 — Companion Android App & Offline On-Device AI (`/android`) *(Deferred — Gated Behind Phase 4)*

> **Sequencing Rule:** Do not initialize `/android` until the **Phase 4 Exit Gate** is signed off.

Extend the shared `/client` web UI into a native Android companion that supports offline practice while preserving the Zero-Trust distinction between local practice and server-verified assessments.

### 5.1 Capacitor Native Wrapper
- [ ] Initialize Capacitor inside `/android` wrapping the compiled `/client` web bundle with 100% UI component reuse
- [ ] Configure secure Android network security config (cleartext disabled, HTTPS-only communication with Aegis API and Gemini)
- [ ] Verify APK build and navigation on Android emulator / physical device

### 5.2 Offline Local Storage & Trust-Tier Sync
- [ ] Add local SQLite storage (`@capacitor-community/sqlite`) caching spaced-repetition decks and practice question banks for offline sessions
- [ ] Enforce explicit trust-tier tagging: offline sessions are recorded as `attestation_tier = "unverified_practice"` and never overwrite or inflate server-timed `"verified"` attestations
- [ ] Implement conflict-safe background sync when connectivity returns, submitting practice telemetry to the backend without violating Zero-Trust invariants

### 5.3 On-Device Offline AI Generation (Gemini Nano)
- [ ] Author ADR-006 detailing the Hybrid On-Device + Cloud BYOK AI fallback strategy and hardware capability detection
- [ ] Build Capacitor plugin bridge invoking on-device **Gemini Nano** via Android AICore / ML Kit for zero-network, zero-cost offline quiz generation on supported devices
- [ ] Implement graceful runtime fallback: `Gemini Nano (offline)` → `Cached SQLite Deck (offline)` → `Cloud BYOK Gemini (online)`

### Phase 5 Exit Gate
- Companion Android app runs offline practice decks using local SQLite (and Gemini Nano on supported hardware).
- Online sync cleanly separates `unverified_practice` history from server-timed `verified` assessments in PostgreSQL.
