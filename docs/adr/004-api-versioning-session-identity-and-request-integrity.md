# ADR-004: API Versioning, Session Identity & Request Integrity Model

* **Status:** Accepted
* **Date:** 2026-12-02
* **Context:** Before implementing Phase 2.2 domain endpoints, we must establish a stable API versioning contract, a session/learner identity mechanism, and an authentic request-integrity design that upholds ADR-002's **Untrusted Client** premise. A common anti-pattern in browser/mobile apps is embedding a shared HMAC secret in client code to "sign" outbound requests—any secret shipped to a browser is trivially extractable via DevTools and provides zero security.

## Decision

1. **Explicit URI Path Versioning & RFC 7807 Errors:**
   - All business endpoints live under `/api/v1/...` (e.g., `/api/v1/sessions`, `/api/v1/rounds/{roundId}/answer`), enabling independent evolution of `/client` (Web/PWA) and future Phase 5 `/android` clients without silent breaking changes.
   - All client/server error responses (`400`, `401`, `403`, `409`, `410`, `422`, `429`) follow **RFC 7807 `ProblemDetail`** (`application/problem+json`) via Spring Boot 3's centralized `@RestControllerAdvice`.

2. **Server-Issued Learner & Session Identity:**
   - `POST /api/v1/sessions` creates (or resumes) a learner session in PostgreSQL and returns a server-generated opaque session token (`Authorization: Bearer <token>`), stored as a `SHA-256` hash in PostgreSQL (never plaintext at rest).
   - This enables cross-device spaced-repetition continuity with zero auth friction in Phase 2 while remaining cleanly extensible to OIDC/JWT identity providers later.

3. **Server-Side Cryptographic Binding (`SHA-256` + Server-Only `HMAC-SHA256`):**
   - **No signing secret ever leaves the backend.** The server holds a rotating `AEGIS_SIGNING_SECRET` (injected via GCP Secret Manager in production).
   - On round start (`POST /api/v1/sessions/{sessionId}/rounds`), the backend validates the LLM-generated question payload, canonicalizes it, computes `questionHash = SHA-256(canonicalPayload)`, writes authoritative state (`T0`, correct index, lifelines, `questionHash`) to Redis with strict TTL, and returns a stateless **server-signed `roundToken`**:
     `HMAC-SHA256(AEGIS_SIGNING_SECRET, sessionId + "|" + roundId + "|" + questionHash + "|" + expiresAtEpochMs)`.
   - On answer submission (`POST /api/v1/rounds/{roundId}/answer`), the client sends only `{ "roundToken", "selectedOptionIndex" }`. The backend verifies the `roundToken` signature in constant time (`MessageDigest.isEqual`) before querying Redis, then atomically consumes the Redis round key (`GETDEL` / Lua script).

```mermaid
sequenceDiagram
    participant C as Untrusted Client (PWA)
    participant A as Aegis API (Spring Boot 3)
    participant R as Redis (TTL Store)
    participant P as PostgreSQL

    C->>A: POST /api/v1/sessions/{sid}/rounds (LLM Question JSON)
    A->>A: Jakarta Validation + Canonical SHA-256(question)
    A->>R: SET round:{rid} {answerIdx, hash, T0} EX 30
    A->>A: Sign roundToken = HMAC-SHA256(secret, sid|rid|hash|exp)
    A-->>C: 201 Created { roundId, roundToken, expiresAt }

    C->>A: POST /api/v1/rounds/{rid}/answer { roundToken, selectedOptionIndex }
    A->>A: Constant-time HMAC verify (rejects forged/cross-session tokens)
    A->>R: Atomic GETDEL round:{rid} (rejects expired or replayed submits)
    A->>P: Persist verified attempt + updated SM-2 schedule
    A-->>C: 200 OK { correct, scoreDelta, nextReviewAt }
```

## Consequences

* **Positive:** Zero cryptographic secrets exposed in `/client` JavaScript; prevents round-ID enumeration, cross-session hijacking, payload swapping, and concurrent replay attacks; keeps API contracts versioned and machine-parseable (`ProblemDetail` + OpenAPI 3).
* **Negative:** Requires managing and rotating `AEGIS_SIGNING_SECRET` in Secret Manager (handled declaratively via Terraform in Phase 4); rotating the secret invalidates in-flight ~30s rounds unless dual-key verification is enabled during rotation.
