# ADR-002: Zero-Trust State Validation & Threat Model

* **Status:** Accepted
* **Date:** 2026-12-01
* **Context:** Because trivia question generation happens client-side using a Bring-Your-Own-Key (BYOK) model, the client must be treated as an **Untrusted Client**. A malicious actor could intercept or forge HTTP traffic to submit fabricated scores, bypass response timers, or inject malformed/malicious LLM payloads into the backend.

## Decision

We adopt a **Zero-Trust State Validation** architecture built on three core security controls:

1. **Server-Authoritative Game Loop & Zero Answer Leakage:** The client never submits a score; it only submits the selected option index and server-signed round token. Quizzes are persisted server-side upon generation; during gameplay (and for all challengers joining by Share Code), the backend strips `correctOptionIndex`, explanations, and `expertHint` before returning each question, and records the question start timestamp (`T0`) in Redis with a strict **Time-To-Live (TTL)**. Any answer submitted after the TTL expires is automatically rejected, and explanations are revealed only after atomic answer consumption.
2. **Payload Integrity & Strict Schema Enforcement:** Full quizzes generated client-side by the LLM (including questions, per-option rationales, and hints) are validated against strict Jakarta Bean Validation schemas and immutable Java Records (with Jackson configured to reject unknown JSON properties) and fingerprinted via canonical cryptographic hashes (`SHA-256`) before persistence to mitigate *Insecure Output Handling* and *Prompt Injection*.
3. **API Key Isolation:** The user's Gemini API Key resides exclusively in volatile browser memory (`sessionStorage`) and is never logged, persisted, or transmitted in payloads sent to the Aegis backend. Challengers joining via Share Code require zero LLM API keys.
4. **Explicit Creator vs. Challenger Trust Boundary:** Because BYOK quiz generation executes in the creator's browser, the creator's client briefly observes the raw LLM JSON before `POST /api/v1/quizzes`. Rather than ignoring this boundary, the backend transparently flags creator attempts (`isCreatorRun = true`), limits per-quiz leaderboards to each player's **first blind verified attempt** (`attemptNumber == 1`), and segregates offline practice runs as `UNVERIFIED_PRACTICE`.

## Consequences

* **Positive:** Eliminates the risk of leaking user API keys from our backend (significantly reducing compliance and secret-management overhead) and prevents client-side timer tampering or score spoofing.
* **Negative:** Requires a lightweight round-initialization handshake with the backend before rendering each question to the player (adding ~30–50ms of latency per turn).