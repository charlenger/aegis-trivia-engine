# Aegis Trivia Engine — Domain & API Specification

> **Purpose:** Single source of truth for the functional domain, data aggregates, scoring rules, trust boundaries, and REST API contract. All Phase 2+ backend schemas, Flyway migrations, and frontend API clients derive from this specification.

## 1. Product Overview

Aegis Trivia Engine is an AI-powered **Study Buddy & On-the-Fly Certification Tester** with **Shareable Asynchronous Quiz Challenges**.

Core user capabilities:
1. **Generate a New Quiz:** Pick a topic, difficulty, and number of questions ($N \in [3, 20]$). The client generates the entire quiz in one structured BYOK Gemini call (questions, 4 options, correct answer, right/wrong per-option explanations, and an `expertHint`) and saves it to the backend, which returns a unique **Share Code** (e.g., `AEGIS-7X9K`).
2. **Start a Quiz by Share Code:** Any user enters a Share Code to play the exact same persisted quiz **without needing a Gemini API key**. The backend strips all answers, explanations, and hints before serving each question.
3. **Replay a Previously Completed Quiz:** Any user can replay a completed quiz to drill understanding or improve speed.
4. **Use Suggestions (Lifelines):** During a timed question, the player can invoke **50:50**, **Audience Statistics**, or **Expert Advice** in exchange for a score penalty.
5. **View Personal Statistics & Per-Quiz Leaderboards:** Review personal mastery, accuracy trends, speed-run improvements, spaced-repetition due items, and per-quiz rankings.
6. **Offline Practice & Replay:** Play cached quizzes offline in the Web PWA (IndexedDB) or generate/play offline on the future Android companion (Phase 5), syncing completed practice runs tagged as `UNVERIFIED_PRACTICE`.

---

## 2. Domain Model & Aggregates

```mermaid
erDiagram
    USER_PROFILE ||--o{ QUIZ : creates
    USER_PROFILE ||--o{ QUIZ_ATTEMPT : plays
    USER_PROFILE ||--o{ SPACED_REPETITION_CARD : tracks
    QUIZ ||--|{ QUESTION : contains
    QUIZ ||--o{ QUIZ_ATTEMPT : has
    QUIZ_ATTEMPT ||--|{ QUESTION_ATTEMPT : records
    QUESTION ||--o{ QUESTION_ATTEMPT : answered_in
    QUESTION ||--o{ SPACED_REPETITION_CARD : schedules

    USER_PROFILE {
        uuid id PK "IAM subject (OIDC sub)"
        string display_name
        timestamptz created_at
    }

    QUIZ {
        uuid id PK
        string share_code UK "Short shareable code"
        uuid creator_id FK
        string topic
        string difficulty "EASY | MEDIUM | HARD"
        int question_count
        string content_hash "Canonical SHA-256"
        timestamptz created_at
    }

    QUESTION {
        uuid id PK
        uuid quiz_id FK
        int position "0-based order"
        text prompt
        jsonb options "4 choices"
        int correct_option_index "0..3 (server-only)"
        text correct_explanation
        jsonb option_rationales "1-sentence rationale per option"
        text expert_hint "Revealed only on Expert lifeline"
        string question_hash "Canonical SHA-256"
    }

    QUIZ_ATTEMPT {
        uuid id PK
        uuid quiz_id FK
        uuid user_id FK
        int attempt_number "1 = first blind run; >1 = replay"
        string attestation_tier "VERIFIED | UNVERIFIED_PRACTICE"
        string status "IN_PROGRESS | COMPLETED | ABANDONED"
        boolean is_creator_run
        int total_score
        int correct_count
        bigint total_elapsed_ms
        timestamptz started_at
        timestamptz completed_at
    }

    QUESTION_ATTEMPT {
        uuid id PK
        uuid attempt_id FK
        uuid question_id FK
        int selected_option_index "Nullable if expired"
        boolean is_correct
        boolean timed_out
        jsonb lifelines_used "FIFTY_FIFTY, AUDIENCE, EXPERT"
        int score_awarded
        bigint elapsed_ms
        timestamptz answered_at
    }

    SPACED_REPETITION_CARD {
        uuid id PK
        uuid user_id FK
        string question_hash
        double ease_factor
        int interval_days
        int repetition_count
        timestamptz next_review_at
    }
```

### Key Domain Invariants
- **Quiz Immutability:** Once saved, a `Quiz` and its `Question` rows are immutable so every challenger and replay evaluates the exact same content.
- **Zero Answer Leakage:** Endpoints serving active quiz questions NEVER return `correctOptionIndex`, `correctExplanation`, `optionRationales`, or `expertHint` until the player either invokes `EXPERT` (revealing only `expertHint`) or submits/expires their answer (revealing `correctOptionIndex`, `correctExplanation`, and all `optionRationales`).
- **Creator vs. Challenger Trust Boundary:** Because `Quiz` generation uses client-side BYOK Gemini, the creator's browser briefly handles the raw LLM JSON before `POST /api/v1/quizzes`. Attempts by the creator are transparently flagged (`isCreatorRun = true`); challenger runs (`isCreatorRun = false`) never receive answers prior to submission.
- **First-Run Leaderboard Fairness:** Only `VERIFIED` attempts with `attemptNumber == 1` qualify for the **Per-Quiz Leaderboard** (ranked by `totalScore DESC, totalElapsedMs ASC`). Subsequent replays (`attemptNumber > 1`) update **Personal Statistics** (personal best score, speed-run time, mastery trend) without overwriting leaderboard rank.
- **Offline Provenance Separation:** Offline runs synced from Web PWA cache or Android SQLite are always stored with `attestationTier = UNVERIFIED_PRACTICE` and never enter verified leaderboards.

---

## 3. Scoring & Lifelines Specification

All scoring and lifeline effects are computed **exclusively on the server**.

### Per-Question Scoring Formula
- **Wrong answer or TTL expired:** `0` points.
- **Correct answer:**
  - **Base points:** `100`
  - **Speed bonus:** Up to `+50` points proportional to remaining server-measured TTL:
    $$\text{speedBonus} = \left\lfloor 50 \times \frac{\max(0, \text{ttlMs} - \text{elapsedMs})}{\text{ttlMs}} \right\rfloor$$
  - **Raw score:** $\text{raw} = 100 + \text{speedBonus}$ (range `100..150`)
  - **Lifeline penalties (additive percentage reduction on `raw`, per question):**
    - `FIFTY_FIFTY`: `-25%` (server eliminates 2 random *incorrect* indices; never reveals the correct index)
    - `AUDIENCE`: `-25%` (server computes plausible weighted poll percentages across remaining options biased toward the correct answer based on difficulty — zero extra LLM tokens)
    - `EXPERT`: `-35%` (server reveals the pre-generated `expertHint` — zero extra LLM tokens)
  - **Final awarded points (with floor):**
    $$\text{penaltyRatio} = \min(0.85,\; \sum_{l \in \text{lifelinesUsed}} \text{penalty}(l))$$
    $$\text{scoreAwarded} = \max\left(10,\; \left\lfloor \text{raw} \times (1 - \text{penaltyRatio}) \right\rfloor\right)$$

*Worked Example:* Correct answer submitted halfway through a 30s timer (`speedBonus = 25`, `raw = 125`) after using `FIFTY_FIFTY` (`-25%`) and `EXPERT` (`-35%`, total penalty `60%`): $\max(10, \lfloor 125 \times 0.40 \rfloor) = 50$ points. Using all three lifelines (`-85%`) still yields at least `10` points if answered correctly within TTL.

### Per-Question Lifeline Rules
- Each lifeline type (`FIFTY_FIFTY`, `AUDIENCE`, `EXPERT`) may be invoked **at most once per question attempt**, enforced atomically in Redis while the question's TTL timer is active.
- Invoking a lifeline after TTL expiration or after submitting an answer is rejected (`409 Conflict` / `410 Gone`).

---

## 4. Identity & Access Management (IAM)

- **Managed OIDC/JWT IdP (Supabase Auth):** Handles signup, login, password/OAuth flows, and issues signed JWTs (`sub` = canonical `userId`). Zero password hashes or credential-reset flows live in our Java codebase.
- **Spring Boot 3 OAuth2 Resource Server:** Validates bearer JWTs cryptographically against the IdP's JWKS endpoint on protected routes and maps `sub` to `USER_PROFILE`.
- **Guest Challenger Option (Optional/Configurable):** Unauthenticated guests may view quiz metadata by Share Code; authenticated users persist verified leaderboard entries, replay history, and cross-device statistics.

---

## 5. REST API Contract (`/api/v1`)

All error responses use **RFC 7807 `ProblemDetail`** (`application/problem+json`). Inbound DTOs are immutable Java 21 `record`s validated via Jakarta Bean Validation + Jackson `FAIL_ON_UNKNOWN_PROPERTIES=true`.

### Quiz Management & Discovery
| Method | Path | Auth | Purpose |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/quizzes` | Bearer JWT | Validate and persist a BYOK-generated quiz; returns `quizId`, `shareCode`, and sanitized summary |
| `GET` | `/api/v1/quizzes/{shareCode}` | Public / JWT | Fetch quiz metadata (topic, difficulty, question count, creator display name) — **never** answers or questions |
| `GET` | `/api/v1/users/me/quizzes` | Bearer JWT | List quizzes created or previously played by the user (for replay & sharing) |

### Server-Authoritative Gameplay Loop
| Method | Path | Auth | Purpose |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/quizzes/{quizId}/attempts` | Bearer JWT | Start a new `QuizAttempt` (automatically assigns `attemptNumber = 1` for first blind run or `>1` for replay) |
| `POST` | `/api/v1/attempts/{attemptId}/questions/{position}/start` | Bearer JWT | Server starts Redis `T0` + strict TTL timer, mints server-signed `roundToken`, and returns **sanitized** question (`prompt`, `options`, `expiresAt`, `roundToken`) |
| `POST` | `/api/v1/attempts/{attemptId}/questions/{position}/lifelines/{type}` | Bearer JWT | Atomically record lifeline usage (`FIFTY_FIFTY`, `AUDIENCE`, `EXPERT`) on active Redis timer and return eliminated indices / audience percentages / `expertHint` |
| `POST` | `/api/v1/attempts/{attemptId}/questions/{position}/answer` | Bearer JWT | Verify `roundToken` (constant-time HMAC), atomically consume Redis key (`GETDEL`), compute server-authoritative score, persist `QuestionAttempt` + SM-2 update, and reveal `correctOptionIndex`, `correctExplanation`, and `optionRationales` |

### Leaderboards, Statistics & Offline Sync
| Method | Path | Auth | Purpose |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/quizzes/{quizId}/leaderboard` | Public / JWT | Top verified **first-run** attempts for this quiz (`totalScore DESC, totalElapsedMs ASC`, indicating `isCreatorRun`) |
| `GET` | `/api/v1/users/me/stats` | Bearer JWT | Personal dashboard: accuracy, total quizzes played, per-quiz replay speed improvements, and due spaced-repetition review queue |
| `POST` | `/api/v1/attempts/offline-sync` | Bearer JWT | Ingest offline practice runs (PWA cache / Phase 5 Android) strictly tagged `UNVERIFIED_PRACTICE` |

---

## 6. Event-Driven Choreography, Lightweight CQRS & Cross-Cutting Guardrails

Per [ADR-005](adr/005-modular-monolith-event-driven-cqrs-and-local-k8s.md), the backend separates strongly consistent **Command** writes from eventually consistent **Query** projections using **Spring Modulith** bounded modules (`quiz`, `gameplay`, `leaderboard`, `stats`):

- **Primary Domain Event (`QuizAttemptCompletedEvent`):** Emitted transactionally via the **PostgreSQL Outbox** when a player finishes or exhausts all questions in a `QuizAttempt`. Carries `{ eventId, attemptId, quizId, userId, attemptNumber, attestationTier, isCreatorRun, totalScore, totalElapsedMs, questionOutcomes[], occurredAt }`.
- **Choreography Consumers (Idempotent + DLQ):**
  1. **`leaderboard` module:** Consumes `QuizAttemptCompletedEvent`, ignores `attemptNumber > 1` and `UNVERIFIED_PRACTICE`, deduplicates by `eventId`, and upserts the per-quiz ranking read model (PostgreSQL projection / Redis Sorted Set).
  2. **`stats` module:** Consumes `QuizAttemptCompletedEvent`, deduplicates by `eventId`, updates personal accuracy/speed-run aggregates, and recalculates SM-2 `SPACED_REPETITION_CARD` schedules.
  3. **Failure Handling:** Transient failures retry with bounded exponential backoff; unrecoverable poison events route to a **Dead-Letter Queue (DLQ)** for inspection without blocking healthy traffic.
- **Cross-Cutting Security & Operational Invariants:**
  - **Share Code Entropy & Anti-Enumeration:** Share codes use high-entropy Base32/NanoID (e.g., `AEGIS-7X9K2M`, never sequential integers) protected by per-IP rate limiting on `GET /api/v1/quizzes/{shareCode}`.
  - **Observability & Correlation:** Every request and async event carries an `X-Correlation-Id` / trace ID in structured JSON logs (never logging JWTs, PII, or BYOK keys).
  - **Privacy / Data Minimization:** Only OIDC `sub` UUID and optional display name are stored in `USER_PROFILE` (zero passwords or emails in our database).

