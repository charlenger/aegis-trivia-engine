# ADR-003: Backend Runtime Selection — Java 21 & Spring Boot 3

* **Status:** Superseded by [ADR-006](006-upgrade-backend-runtime-to-java-25-lts.md) (originally Accepted 2026-12-02)
* **Date:** 2026-12-02
* **Context:** The Aegis Core Game & Security API serves as the sole authoritative trust boundary for verifiable timed assessments, cryptographic question hashing (`SHA-256`), Redis TTL / atomic anti-cheat enforcement, and PostgreSQL spaced-repetition telemetry. While initial architecture sketches considered Python/FastAPI, we require a backend runtime offering compile-time type safety, mature enterprise security primitives, deterministic schema validation, and reproducible builds while still meeting our **Scale-to-Zero** constraint on GCP Cloud Run (ADR-001).

## Decision

We standardize `/backend` on **Java 21 LTS (Eclipse Temurin)**, **Spring Boot 3**, and **Maven (via the `./mvnw` wrapper)**:

1. **Strict Validation & Immutable Contracts:** Inbound payloads are modeled as immutable **Java Records** enforced via **Jakarta Bean Validation** (`@Valid`, `@NotBlank`, `@Size`, `@Min`/`@Max`) and strict Jackson deserialization (`spring.jackson.deserialization.fail-on-unknown-properties=true`) to reject unexpected/spoofed fields (such as forged scores) at the API boundary.
2. **High-Concurrency I/O without Reactive Complexity:** Enable **Java 21 Virtual Threads** (`spring.threads.virtual.enabled=true`) so synchronous JDBC (PostgreSQL) and Lettuce (Redis) calls scale cleanly under burst traffic without WebFlux complexity.
3. **Enterprise Data & Security Ecosystem:** Use **Spring Data JPA + Flyway** for versioned relational migrations, **Spring Data Redis** (with Lua scripts / `GETDEL`) for atomic TTL consumption and rate limiting, **Spring Security** for CORS and HTTP security headers, and **Spring Boot Actuator** (`/actuator/health/liveness`, `/actuator/health/readiness`) for container probes.
4. **Scale-to-Zero Cold-Start Mitigation:** Package `/backend` in a hardened multi-stage container based on `eclipse-temurin:21-jre-alpine` (non-root user) using Spring Boot layered JARs and **AppCDS (Class Data Sharing)** to minimize Cloud Run cold-start latency and memory footprint.
5. **Reproducible Builds:** Commit the Maven Wrapper (`mvnw` / `mvnw.cmd`) so local development and GitHub Actions CI run the exact pinned Maven version with zero environment drift.

## Consequences

* **Positive:** Compile-time type checking catches contract bugs before runtime; Spring Security, Flyway, Actuator, and Testcontainers provide production-grade defaults out of the box; Java 21 Virtual Threads simplify concurrent backend code.
* **Negative:** Higher baseline memory footprint and slightly longer cold starts on GCP Cloud Run compared to lightweight scripting or Go runtimes—explicitly mitigated via slim `jre-alpine` images, JVM container-aware heap flags (`-XX:MaxRAMPercentage`), and AppCDS (with an optional path to Spring AOT / GraalVM Native Image if sub-second cold starts become a hard requirement).
