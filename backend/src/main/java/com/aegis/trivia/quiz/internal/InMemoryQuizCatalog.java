package com.aegis.trivia.quiz.internal;

import com.aegis.trivia.quiz.CreateQuizRequest;
import com.aegis.trivia.quiz.Difficulty;
import com.aegis.trivia.quiz.QuestionDraft;
import com.aegis.trivia.quiz.QuizCatalog;
import com.aegis.trivia.quiz.QuizQuestionView;
import com.aegis.trivia.quiz.QuizSnapshot;
import com.aegis.trivia.quiz.QuizSummary;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * In-memory Demo 1 implementation of {@link QuizCatalog}.
 * Pre-seeded with two realistic technical assessments so the UI and contract tests
 * work immediately with zero external database or LLM key required.
 */
@Service
class InMemoryQuizCatalog implements QuizCatalog {

    private static final String SHARE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    static final UUID SEED_ZERO_TRUST_QUIZ_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    static final UUID SEED_JAVA25_QUIZ_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");

    private final Map<UUID, QuizSnapshot> quizzesById = new ConcurrentHashMap<>();
    private final Map<String, UUID> quizIdByShareCode = new ConcurrentHashMap<>();

    InMemoryQuizCatalog() {
        seedDemoQuizzes();
    }

    @Override
    public QuizSummary createQuiz(String userId, String displayName, CreateQuizRequest request) {
        UUID quizId = UUID.randomUUID();
        String shareCode = generateUniqueShareCode();
        return storeQuiz(quizId, shareCode, userId, displayName, request, Instant.now());
    }

    @Override
    public Optional<QuizSummary> findByShareCode(String shareCode) {
        UUID id = quizIdByShareCode.get(normalizeShareCode(shareCode));
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(quizzesById.get(id)).map(QuizSnapshot::summary);
    }

    @Override
    public Optional<QuizSummary> findSummaryById(UUID quizId) {
        return Optional.ofNullable(quizzesById.get(quizId)).map(QuizSnapshot::summary);
    }

    @Override
    public Optional<QuizSnapshot> findSnapshotById(UUID quizId) {
        return Optional.ofNullable(quizzesById.get(quizId));
    }

    @Override
    public List<QuizSummary> listAll() {
        return quizzesById.values().stream()
                .map(QuizSnapshot::summary)
                .sorted(Comparator.comparing(QuizSummary::createdAt).reversed())
                .toList();
    }

    private QuizSummary storeQuiz(
            UUID quizId,
            String shareCode,
            String userId,
            String displayName,
            CreateQuizRequest request,
            Instant createdAt) {
        List<QuizQuestionView> questions = new ArrayList<>();
        StringBuilder canonicalQuiz = new StringBuilder()
                .append(request.topic().trim().toLowerCase(Locale.ROOT))
                .append('|')
                .append(request.difficulty().name());

        for (int i = 0; i < request.questions().size(); i++) {
            QuestionDraft draft = request.questions().get(i);
            String questionHash = sha256(canonicalizeQuestion(draft));
            canonicalQuiz.append('|').append(questionHash);
            questions.add(new QuizQuestionView(
                    UUID.nameUUIDFromBytes((quizId + ":" + i).getBytes(StandardCharsets.UTF_8)),
                    i,
                    draft.prompt().trim(),
                    draft.options().stream().map(String::trim).toList(),
                    draft.correctOptionIndex(),
                    draft.correctExplanation().trim(),
                    draft.optionRationales().stream().map(String::trim).toList(),
                    draft.expertHint().trim(),
                    questionHash));
        }

        QuizSummary summary = new QuizSummary(
                quizId,
                shareCode,
                request.topic().trim(),
                request.difficulty(),
                questions.size(),
                displayName,
                sha256(canonicalQuiz.toString()),
                createdAt);

        quizzesById.put(quizId, new QuizSnapshot(summary, userId, questions));
        quizIdByShareCode.put(normalizeShareCode(shareCode), quizId);
        return summary;
    }

    private String generateUniqueShareCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder code = new StringBuilder("AEGIS-");
            for (int i = 0; i < 6; i++) {
                code.append(SHARE_ALPHABET.charAt(RANDOM.nextInt(SHARE_ALPHABET.length())));
            }
            String candidate = code.toString();
            if (!quizIdByShareCode.containsKey(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to mint unique share code");
    }

    private static String normalizeShareCode(String raw) {
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private static String canonicalizeQuestion(QuestionDraft draft) {
        return draft.prompt().trim().toLowerCase(Locale.ROOT)
                + "|"
                + String.join("||", draft.options().stream().map(o -> o.trim().toLowerCase(Locale.ROOT)).toList())
                + "|"
                + draft.correctOptionIndex();
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private void seedDemoQuizzes() {
        CreateQuizRequest zeroTrustQuiz = new CreateQuizRequest(
                "Zero-Trust & Cloud Security Architecture",
                Difficulty.MEDIUM,
                List.of(
                        new QuestionDraft(
                                "Why must a Kubernetes or Cloud Run /liveness probe NEVER check PostgreSQL or Redis connectivity?",
                                List.of(
                                        "Because health endpoints cannot open TCP sockets",
                                        "Because a brief database blip would trigger cascading container restart storms across all healthy JVMs",
                                        "Because Spring Boot Actuator only supports one health group",
                                        "Because Redis connections cannot time out"),
                                1,
                                "Liveness verifies whether the JVM process itself is deadlocked. Including external dependencies causes the orchestrator to kill healthy containers during a transient DB/cache outage, turning a brief blip into a full restart storm.",
                                List.of(
                                        "Incorrect: Health endpoints can open sockets, which is exactly what /readiness does.",
                                        "Correct: Separating liveness from readiness lets the orchestrator stop routing traffic without killing healthy JVMs.",
                                        "Incorrect: Spring Boot Actuator supports custom health groups such as liveness and readiness.",
                                        "Incorrect: Redis clients like Lettuce enforce configurable command timeouts."),
                                "Think about what happens to your backend fleet if Redis restarts for 5 seconds and every container fails liveness simultaneously."),
                        new QuestionDraft(
                                "Why is embedding a static HMAC signing secret in browser JavaScript considered security theater?",
                                List.of(
                                        "Browsers cannot run SHA-256 natively",
                                        "HMAC only works over gRPC, not REST",
                                        "Any secret shipped to an untrusted client can be extracted in DevTools and used to forge requests",
                                        "CORS headers strip HMAC signatures automatically"),
                                2,
                                "In a Zero-Trust model, the browser is an untrusted execution environment. Any static secret bundled into JS can be inspected and reused to forge arbitrary signed payloads; integrity tokens must be minted server-side.",
                                List.of(
                                        "Incorrect: Web Crypto API supports SHA-256 and HMAC natively in every modern browser.",
                                        "Incorrect: HMAC is transport-agnostic and works over HTTP/REST.",
                                        "Correct: Secrets in client code are public by definition; keep HMAC keys strictly server-side.",
                                        "Incorrect: CORS governs cross-origin browser reads and does not strip custom payload fields."),
                                "Ask yourself: if an attacker opens Chrome DevTools on your SPA, what can they read?"),
                        new QuestionDraft(
                                "In a server-authoritative timed quiz backed by Redis, why is atomic GETDEL (or a Lua script) preferred over GET followed by DEL?",
                                List.of(
                                        "GETDEL encrypts the payload in transit",
                                        "GET followed by DEL allows concurrent double-submit race conditions (TOCTOU)",
                                        "Redis deprecates the GET command in version 7",
                                        "GETDEL bypasses Redis memory limits"),
                                1,
                                "Two simultaneous HTTP requests can both succeed on GET before either executes DEL (a classic Time-of-Check to Time-of-Use race condition). GETDEL executes atomically on Redis's single-threaded loop so only one submission wins.",
                                List.of(
                                        "Incorrect: Transit encryption is provided by TLS (rediss://), not Redis commands.",
                                        "Correct: Atomic read-and-delete guarantees single-use consumption even under concurrent replay bursts.",
                                        "Incorrect: GET remains a core Redis command in all versions.",
                                        "Incorrect: Memory policies such as noeviction apply independently of GETDEL."),
                                "Consider what happens if a script fires two identical POST /answer requests 1 millisecond apart."),
                        new QuestionDraft(
                                "Which Content Security Policy (CSP) directive directly mitigates XSS exfiltration of a user's BYOK Gemini API key to an attacker's server?",
                                List.of(
                                        "font-src 'self'",
                                        "connect-src restricted strictly to the Aegis API and generativelanguage.googleapis.com",
                                        "img-src 'none'",
                                        "frame-ancestors 'self'"),
                                1,
                                "Restricting connect-src controls which origins fetch(), XMLHttpRequest, and WebSockets may contact, blocking malicious scripts from transmitting stolen sessionStorage keys to attacker domains.",
                                List.of(
                                        "Incorrect: font-src only governs web font downloads.",
                                        "Correct: Locking down connect-src blocks unauthorized outbound XHR/fetch exfiltration endpoints.",
                                        "Incorrect: img-src only restricts image loading (though tightening it also helps against pixel beacons).",
                                        "Incorrect: frame-ancestors prevents clickjacking, not outbound fetch exfiltration."),
                                "Look for the directive that governs outbound fetch() and XHR network destinations.")));

        CreateQuizRequest java25Quiz = new CreateQuizRequest(
                "Java 25 LTS & Spring Boot 3 Mastery",
                Difficulty.HARD,
                List.of(
                        new QuestionDraft(
                                "What key concurrency improvement in Java 25 (JEP 491) directly benefits Spring Boot services running with Virtual Threads enabled?",
                                List.of(
                                        "Removal of the Garbage Collector",
                                        "Virtual Threads can unmount inside synchronized blocks without pinning OS carrier threads",
                                        "Automatic conversion of SQL queries into NoSQL",
                                        "Disabling all thread pools in Tomcat"),
                                1,
                                "In Java 21, blocking I/O inside a synchronized block pinned the virtual thread to its OS carrier thread. JEP 491 in Java 25 allows virtual threads to unmount cleanly from synchronized monitors, preventing carrier starvation.",
                                List.of(
                                        "Incorrect: Java 25 retains modern low-latency GCs such as G1 and Generational ZGC.",
                                        "Correct: JEP 491 eliminates synchronized-block pinning, making legacy JDBC/driver locks safe for virtual threads.",
                                        "Incorrect: Virtual Threads optimize thread scheduling, not query languages.",
                                        "Incorrect: Spring Boot configures Tomcat to spawn virtual threads per request rather than removing concurrency."),
                                "Recall the main Virtual Threads caveat engineers worried about in Java 21 with legacy synchronized libraries."),
                        new QuestionDraft(
                                "Why does Spring Boot 3's GlobalExceptionHandler extend ResponseEntityExceptionHandler when spring.mvc.problemdetails.enabled=true?",
                                List.of(
                                        "To disable HTTP 404 responses completely",
                                        "So Spring Boot's default ProblemDetailsExceptionHandler backs off cleanly while preserving RFC 7807 handling for framework errors",
                                        "Because @RestControllerAdvice cannot compile without extending it",
                                        "To force XML responses instead of JSON"),
                                1,
                                "Spring Boot auto-registers ProblemDetailsExceptionHandler using @ConditionalOnMissingBean(ResponseEntityExceptionHandler.class). Extending it avoids ordering collisions and preserves built-in RFC 7807 handling for 404/405/415.",
                                List.of(
                                        "Incorrect: 404 responses stay enabled and formatted as RFC 7807 ProblemDetail.",
                                        "Correct: Extending it lets your custom handler own validation/JSON errors cleanly without competing against Spring's default advice.",
                                        "Incorrect: @RestControllerAdvice can annotate any class, though it won't suppress Spring's built-in handler.",
                                        "Incorrect: ProblemDetail serializes as application/problem+json by default."),
                                "Think about Spring Boot's @ConditionalOnMissingBean auto-configuration mechanism."),
                        new QuestionDraft(
                                "How does Spring Modulith enforce modular monolith boundaries during CI builds?",
                                List.of(
                                        "By spinning up a separate Docker container per package",
                                        "By running ArchUnit bytecode verification (ApplicationModules.verify()) to block cycles and internal package leaks",
                                        "By rewriting Java code into Python",
                                        "By requiring a running Kafka cluster during unit tests"),
                                1,
                                "Spring Modulith scans top-level packages as bounded modules and uses ArchUnit in JUnit tests to fail the build whenever a module creates a cycle or imports another module's internal sub-package.",
                                List.of(
                                        "Incorrect: Spring Modulith runs inside a single deployable JAR/container.",
                                        "Correct: ApplicationModules.verify() turns architectural rules into an automated CI fitness function.",
                                        "Incorrect: It operates purely on Java/JVM bytecode.",
                                        "Incorrect: Modularity verification runs purely in-memory with zero external brokers."),
                                "Remember the fitness function test we added in ModularityArchitectureTest.")));

        storeQuiz(
                SEED_ZERO_TRUST_QUIZ_ID,
                "AEGIS-ZT42",
                "seed-maya",
                "Maya Chen",
                zeroTrustQuiz,
                Instant.parse("2026-12-06T10:00:00Z"));
        storeQuiz(
                SEED_JAVA25_QUIZ_ID,
                "AEGIS-JV25",
                "seed-luca",
                "Luca Rossi",
                java25Quiz,
                Instant.parse("2026-12-06T12:30:00Z"));
    }
}
