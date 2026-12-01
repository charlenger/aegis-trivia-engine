# ADR-001: Hybrid BYOK AI & Scale-to-Zero Cloud Architecture

## Status
Accepted (2026-11-30)

## Context
We are building a single-player, asynchronous **Zero-Trust Gamified Assessment & Spaced-Repetition Engine**. Rather than relying on mutable local browser storage, a dedicated cloud backend is required to enforce verifiable timed assessments (server-side Redis TTL timers), persist cross-device spaced-repetition telemetry (PostgreSQL), and govern curated prompt contracts and rate limits. Key constraints:
- **Zero-Cost Idle Infrastructure:** Cloud operational costs must remain near €0/month during low/zero traffic.
- **Zero-Trust Client Validation:** Question generation leverages client-side/BYOK LLMs to eliminate server-side token costs, requiring strict server-side state validation, anti-tampering, and semantic deduplication.
- **Security-First Delivery:** Automated SAST, SCA, and container scanning enforced in CI/CD.

## Decision
1. **Hybrid AI Model (BYOK):** The client interacts directly with the user's LLM provider (e.g., Gemini API) using structured JSON schemas. The backend never stores user API keys.
2. **Stateless Backend & State Machine:** Game sessions, lifelines (50:50, Expert), scoring, and question deduplication are enforced server-side.
3. **Scale-to-Zero Stack:** Containerized backend deployed on GCP Cloud Run, managed PostgreSQL (Supabase), and serverless Redis (Upstash), provisioned via Terraform.

## Consequences
- **Positive:** Near-zero baseline cost; high horizontal scalability; strong separation between untrusted AI generation and trusted state management.
- **Negative:** Cold-start latency on Cloud Run; client requires network access to both the LLM provider and the backend API.
