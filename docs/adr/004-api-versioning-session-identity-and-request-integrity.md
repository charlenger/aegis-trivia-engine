# ADR-004: API Versioning, OIDC/JWT IAM & Request Integrity Model

* **Status:** Accepted (Revised 2026-12-02 following Domain Discovery — see [`docs/domain-spec.md`](../domain-spec.md))
* **Date:** 2026-12-02
* **Context:** Following functional domain discovery, Aegis manages persisted immutable **Quizzes** (generated upfront via BYOK Gemini and shared via short **Share Codes**), per-user **Quiz Attempts** (separating first blind runs from speed/understanding replays), three score-penalizing **Lifelines** (`50:50`, `Audience`, `Expert`), per-quiz **Leaderboards**, and cross-device **User Statistics**. We must define the API versioning contract, cloud IAM strategy, and request-integrity design while upholding ADR-002's **Untrusted Client** premise (never embedding static HMAC secrets in client JavaScript).

## Decision

1. **Explicit URI Path Versioning & RFC 7807 Errors:**
   - All business endpoints live under `/api/v1/...` (defined in [`docs/domain-spec.md`](../domain-spec.md)), enabling independent evolution of `/client` (Web/PWA) and future Phase 5 `/android` clients without breaking changes.
   - All error responses (`400`, `401`, `403`, `404`, `409`, `410`, `422`, `429`) follow **RFC 7807 `ProblemDetail`** (`application/problem+json`) via centralized `@RestControllerAdvice`.

2. **Cloud-Native IAM via Managed OIDC/JWT + Spring OAuth2 Resource Server:**
   - User registration, login, and credential lifecycle are delegated to a managed OIDC/JWT Identity Provider (**Supabase Auth**, bundled with our managed PostgreSQL tier). Zero password hashes or auth-reset flows are implemented inside `/backend`.
   - Spring Boot 3 acts as a stateless **OAuth2 Resource Server** (`spring-boot-starter-oauth2-resource-server`), verifying Bearer JWT signatures via the IdP's JWKS endpoint and mapping the JWT `sub` claim to `user_profile`. Local/CI testing uses deterministic mock JWTs (`SecurityMockMvcRequestPostProcessors.jwt()`).

3. **Server-Side Answer Stripping & Server-Only `HMAC-SHA256` Binding:**
   - **No signing secret ever leaves the backend.** The server holds a rotating `AEGIS_SIGNING_SECRET` (injected via GCP Secret Manager in production).
   - Quizzes are generated once by Player A and persisted in PostgreSQL (`POST /api/v1/quizzes`), returning a `shareCode`. When any player starts a question (`POST /api/v1/attempts/{attemptId}/questions/{pos}/start`), the backend strips `correctOptionIndex`, `correctExplanation`, `optionRationales`, and `expertHint`, writes active timer state (`T0`, lifelinesUsed) to Redis with strict TTL, and issues a server-signed `roundToken`:
     `HMAC-SHA256(AEGIS_SIGNING_SECRET, userId + "|" + attemptId + "|" + questionId + "|" + expiresAtEpochMs)`.
   - On lifeline invocation or answer submission, the backend verifies `roundToken` in constant time (`MessageDigest.isEqual`) *before* touching Redis, then atomically updates/consumes the Redis round key (`GETDEL` / Lua script), calculates the server-authoritative score (base + speed bonus minus lifeline penalties), persists the `QuestionAttempt`, and reveals the explanations.

```mermaid
sequenceDiagram
    participant A as Creator (BYOK Client)
    participant B as Challenger (No API Key Needed)
    participant API as Aegis API (Spring Boot 3)
    participant R as Redis (TTL + Lifelines)
    participant DB as PostgreSQL

    A->>API: POST /api/v1/quizzes (Bearer JWT + Full Quiz JSON)
    API->>API: Jakarta Validation + Canonical SHA-256
    API->>DB: Persist immutable Quiz & Questions
    API-->>A: 201 Created { quizId, shareCode: "AEGIS-7X9K" }

    B->>API: POST /api/v1/quizzes/{quizId}/attempts (Bearer JWT)
    API->>DB: Create QuizAttempt (attemptNumber=1, VERIFIED)
    API-->>B: 201 Created { attemptId, attemptNumber: 1 }

    B->>API: POST /api/v1/attempts/{aid}/questions/0/start
    API->>R: SET round:{aid}:0 {T0, lifelines=[]} EX 30
    API->>API: Sign roundToken = HMAC-SHA256(secret, uid|aid|qid|exp)
    API-->>B: 200 OK { prompt, options, expiresAt, roundToken } (Answers Stripped!)

    opt Player uses Suggestion (50:50 / Audience / Expert)
        B->>API: POST /api/v1/attempts/{aid}/questions/0/lifelines/FIFTY_FIFTY
        API->>R: Atomically mark FIFTY_FIFTY used on active TTL
        API-->>B: 200 OK { eliminatedIndices: [1, 3] }
    end

    B->>API: POST /api/v1/attempts/{aid}/questions/0/answer { roundToken, selectedOptionIndex }
    API->>API: Constant-time HMAC verify
    API->>R: Atomic GETDEL round:{aid}:0 (rejects expired/replayed)
    API->>DB: Persist QuestionAttempt + Score + SM-2 + First-Run Leaderboard
    API-->>B: 200 OK { isCorrect, scoreAwarded, correctOptionIndex, explanations }
```

## Consequences

* **Positive:** Eliminates custom credential-storage security liability; enables zero-API-key challenger gameplay via Share Codes; prevents answer peeking, round-ID enumeration, cross-user hijacking, and concurrent double-submit replays; keeps leaderboard fairness intact by ranking only `attemptNumber == 1` verified runs.
* **Negative:** Introduces an IdP dependency (Supabase Auth JWKS) in production and requires rotating `AEGIS_SIGNING_SECRET` cleanly in GCP Secret Manager (handled declaratively via Terraform in Phase 4).
