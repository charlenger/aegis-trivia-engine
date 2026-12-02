# ADR-002: Zero-Trust State Validation & Threat Model

* **Status:** Accepted
* **Date:** 2026-12-01
* **Context:** Because trivia question generation happens client-side using a Bring-Your-Own-Key (BYOK) model, the client must be treated as an **Untrusted Client**. A malicious actor could intercept or forge HTTP traffic to submit fabricated scores, bypass response timers, or inject malformed/malicious LLM payloads into the backend.

## Decision

We adopt a **Zero-Trust State Validation** architecture built on three core security controls:

1. **Server-Authoritative Game Loop:** The client never submits a score; it only submits the question ID and the selected option index. The backend records the round start timestamp (`T0`) in Redis with a strict **Time-To-Live (TTL)**. Any answer submitted after the TTL expires is automatically rejected.
2. **Payload Integrity & Strict Schema Enforcement:** Questions generated client-side by the LLM are registered with the backend at the start of each round via a cryptographic hash (`SHA-256`) and validated against strict Jakarta Bean Validation schemas and immutable Java Records (with Jackson configured to reject unknown JSON properties) to mitigate *Insecure Output Handling* and *Prompt Injection* toward persistent storage.
3. **API Key Isolation:** The user's Gemini API Key resides exclusively in volatile browser memory (`sessionStorage`) and is never logged, persisted, or transmitted in payloads sent to the Aegis backend.

## Consequences

* **Positive:** Eliminates the risk of leaking user API keys from our backend (significantly reducing compliance and secret-management overhead) and prevents client-side timer tampering or score spoofing.
* **Negative:** Requires a lightweight round-initialization handshake with the backend before rendering each question to the player (adding ~30–50ms of latency per turn).