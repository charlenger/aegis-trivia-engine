import type { CreateQuizRequest, Difficulty, QuestionDraft } from '../api/client';

const SESSION_STORAGE_KEY = 'aegis_byok_gemini_key';

/**
 * Volatile browser-only key storage (ADR-002 Control #3).
 * Uses sessionStorage exclusively (cleared on tab close) and is NEVER transmitted to Aegis backend.
 */
export function getStoredByokKey(): string {
  return sessionStorage.getItem(SESSION_STORAGE_KEY) ?? '';
}

export function saveByokKey(key: string): void {
  const trimmed = key.trim();
  if (trimmed) {
    sessionStorage.setItem(SESSION_STORAGE_KEY, trimmed);
  } else {
    sessionStorage.removeItem(SESSION_STORAGE_KEY);
  }
}

export function clearByokKey(): void {
  sessionStorage.removeItem(SESSION_STORAGE_KEY);
}

/**
 * Demo 1 simulated BYOK quiz generator conforming strictly to OpenAPI CreateQuizRequest.
 * In Iteration 3, this function swaps seamlessly to a direct browser-to-Gemini REST call
 * using structured JSON output schema while keeping the exact same return contract.
 */
export async function generateQuizDraft(
  topic: string,
  difficulty: Difficulty,
  questionCount: number,
): Promise<CreateQuizRequest> {
  const cleanTopic = topic.trim() || 'Cloud Architecture Fundamentals';
  const clampedCount = Math.min(20, Math.max(3, questionCount));

  // Small realistic delay so the user feels the async generation UX
  await new Promise((resolve) => setTimeout(resolve, 450));

  const templates: Array<(t: string, d: Difficulty, n: number) => QuestionDraft> = [
    (t, d) => ({
      prompt: `[${d}] When designing a production system around ${t}, which architectural control best enforces Zero-Trust boundaries?`,
      options: [
        'Validate every inbound contract strictly at the server boundary and never trust client-supplied scores',
        'Rely solely on hidden frontend UI controls to block invalid actions',
        'Embed static shared signing secrets directly inside client JavaScript',
        'Disable input schema validation to reduce latency',
      ],
      correctOptionIndex: 0,
      correctExplanation: `Server-authoritative validation ensures untrusted clients working with ${t} cannot forge state or bypass business invariants.`,
      optionRationales: [
        'Correct: Fail-closed server-side validation is the cornerstone of Zero-Trust architecture.',
        'Incorrect: Client-side UI hides controls visually but can be bypassed trivially via DevTools or curl.',
        'Incorrect: Secrets shipped to browser code are extractable and provide zero cryptographic security.',
        'Incorrect: Skipping schema validation opens the backend to malformed payloads and injection attacks.',
      ],
      expertHint: 'Focus on which side of the trust boundary cannot be modified by browser DevTools.',
    }),
    (t, d) => ({
      prompt: `[${d}] In a scale-to-zero deployment handling ${t}, why should transient timers or rate-limit counters live outside JVM process memory?`,
      options: [
        'Because Java objects cannot store timestamps',
        'Because autoscaling or scale-to-zero restarts wipe local memory and break cross-instance consistency',
        'Because HTTP headers cannot carry timestamps',
        'Because Docker containers prohibit heap allocation',
      ],
      correctOptionIndex: 1,
      correctExplanation: `Externalizing ephemeral state for ${t} to Redis preserves timers across horizontal scaling and scale-to-zero container lifecycles.`,
      optionRationales: [
        'Incorrect: Java Instant and System.nanoTime handle timestamps natively.',
        'Correct: Stateless compute containers can start, stop, or scale out at any moment.',
        'Incorrect: HTTP supports standard Date and custom timestamp headers.',
        'Incorrect: Containers allocate heap normally within configured cgroup limits.',
      ],
      expertHint: 'Think about what happens when Cloud Run routes Request 1 to Instance A and Request 2 to Instance B.',
    }),
    (t, d) => ({
      prompt: `[${d}] What is the primary benefit of contract-first OpenAPI testing when building full-stack features for ${t}?`,
      options: [
        'It eliminates the need for unit tests altogether',
        'It automatically catches schema drift between backend responses and frontend TypeScript clients before deployment',
        'It replaces HTTPS transport encryption',
        'It automatically provisions cloud databases',
      ],
      correctOptionIndex: 1,
      correctExplanation: `Validating both the Spring Boot API and TypeScript client types against one OpenAPI file guarantees ${t} endpoints never drift silently.`,
      optionRationales: [
        'Incorrect: Unit tests are still essential for domain math and edge cases.',
        'Correct: One shared contract catches breaking field renames or type mismatches immediately in CI.',
        'Incorrect: OpenAPI specifies API structure, not TLS transport security.',
        'Incorrect: Infrastructure provisioning is handled declaratively by Terraform (IaC).',
      ],
      expertHint: 'Ask yourself what breaks first when a backend developer renames a JSON field.',
    }),
    (t, d) => ({
      prompt: `[${d}] When modeling ${t} with CQRS and event-driven choreography, why is the Transactional Outbox pattern used?`,
      options: [
        'To avoid the dual-write inconsistency between committing a database transaction and publishing an event',
        'To broadcast raw database passwords over the message bus',
        'To force every read query to block synchronously for 10 seconds',
        'To remove primary keys from relational tables',
      ],
      correctOptionIndex: 0,
      correctExplanation: `Writing domain state and the outgoing event for ${t} in the same ACID database transaction guarantees events are never silently lost on broker failure.`,
      optionRationales: [
        'Correct: Atomic DB + outbox persistence solves the classic dual-write failure mode.',
        'Incorrect: Secrets must never be emitted in events or logs.',
        'Incorrect: CQRS projections aim to keep writes fast while updating read models asynchronously.',
        'Incorrect: Primary keys remain fundamental for relational integrity and idempotency.',
      ],
      expertHint: 'Consider what happens if PostgreSQL commits successfully, then the app crashes right before calling RabbitMQ.',
    }),
    (t, d) => ({
      prompt: `[${d}] Which operational practice best prevents a brief downstream cache outage from causing a full restart storm in a ${t} service?`,
      options: [
        'Pointing both liveness and readiness probes to the exact same heavy SQL query',
        'Keeping /liveness isolated to JVM health while checking external dependencies strictly in /readiness',
        'Disabling all timeouts on database connections',
        'Running containers as root with unlimited memory',
      ],
      correctOptionIndex: 1,
      correctExplanation: `Isolating liveness from readiness lets orchestrators drain traffic from ${t} cleanly during dependency hiccups without kill-looping healthy JVMs.`,
      optionRationales: [
        'Incorrect: Coupling liveness to external DB/cache health triggers cascading restarts during brief outages.',
        'Correct: Readiness stops traffic routing while keeping the JVM warm for automatic reconnection.',
        'Incorrect: Missing timeouts exhaust threads and hang the entire service.',
        'Incorrect: Running as root violates least-privilege container hardening.',
      ],
      expertHint: 'Distinguish between "is this process deadlocked?" and "can it reach its dependencies right now?"',
    }),
  ];

  const questions: QuestionDraft[] = Array.from({ length: clampedCount }, (_, idx) => {
    const base = templates[idx % templates.length](cleanTopic, difficulty, idx + 1);
    if (idx < templates.length) {
      return base;
    }
    return {
      ...base,
      prompt: `Q${idx + 1}: ${base.prompt}`,
    };
  });

  return {
    topic: cleanTopic,
    difficulty,
    questions,
  };
}
