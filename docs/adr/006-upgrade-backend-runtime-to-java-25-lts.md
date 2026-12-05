# ADR-006: Upgrade Backend Runtime to Java 25 LTS

* **Status:** Accepted
* **Date:** 2026-12-05
* **Supersedes:** [ADR-003: Backend Runtime Selection — Java 21 & Spring Boot 3](003-backend-runtime-java-spring-boot.md)
* **Context:** ADR-003 standardized `/backend` on Java 21 LTS and Spring Boot `3.5.3`. With **Java 25 LTS** (Eclipse Temurin) now established as the latest Long-Term Support release and fully supported by Spring Boot `3.5.x` maintenance releases, upgrading before Phase 2.2 domain logic lands gives Aegis a longer LTS support window and key JVM improvements directly aligned with our Scale-to-Zero Cloud Run and Virtual Threads architecture. To isolate risk, we upgrade the JVM and Spring Boot `3.5.x` patch train in lockstep without mixing in a breaking major Spring Boot `4.0` framework migration.

## Decision

1. **Standardize `/backend` on Java 25 LTS (Eclipse Temurin):**
   - Target `<java.version>25</java.version>` in `backend/pom.xml`, compiled and verified locally and in CI on **Eclipse Temurin JDK 25 LTS**.
   - Package Phase 2.7 production containers on `eclipse-temurin:25-jdk-alpine` (builder) → `eclipse-temurin:25-jre-alpine` (non-root runtime).

2. **Upgrade Framework & Bytecode Tooling in Lockstep:**
   - Bump `spring-boot-starter-parent` from `3.5.3` → `3.5.16`, `spring-modulith-bom` from `1.4.1` → `1.4.14`, and `springdoc-openapi-starter-webmvc-ui` from `2.8.6` → `2.8.17` so ASM, ByteBuddy, Hibernate, and ArchUnit (`ModularityArchitectureTest`) natively support Java 25 bytecode (classfile major version `69`).

3. **Leverage Java 25 Runtime Gains for Scale-to-Zero & Concurrency:**
   - **Pinning-Free Virtual Threads (JEP 491):** Java 25 eliminates `synchronized`-block carrier-thread pinning, making Virtual Threads safer for JDBC/HikariCP and Redis I/O under burst concurrency.
   - **AOT Class Loading & Linking (Project Leyden — JEPs 483 / 514 / 515):** Enables ahead-of-time class caching alongside layered JARs in Phase 2.7 to further reduce GCP Cloud Run cold-start latency.

## Consequences

* **Positive:** Extended LTS security support window; faster cold starts via Project Leyden AOT caching; elimination of `synchronized` Virtual Thread pinning; clean non-breaking upgrade verified by `./mvnw clean test` (all JUnit 5 and Spring Modulith ArchUnit fitness tests passing on JDK 25).
* **Negative:** Requires developers and Phase 3 GitHub Actions runners to provision JDK 25 (`temurin` `25`) rather than JDK 21; any future third-party dependency added to `/backend` must support Java 25 bytecode.
