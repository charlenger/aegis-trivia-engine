import type { components } from './generated';

export type Difficulty = components['schemas']['Difficulty'];
export type LifelineType = components['schemas']['LifelineType'];
export type CreateQuizRequest = components['schemas']['CreateQuizRequest'];
export type QuestionDraft = components['schemas']['QuestionDraft'];
export type QuizSummary = components['schemas']['QuizSummary'];
export type AttemptSummary = components['schemas']['AttemptSummary'];
export type ActiveQuestionResponse = components['schemas']['ActiveQuestionResponse'];
export type LifelineResponse = components['schemas']['LifelineResponse'];
export type SubmitAnswerRequest = components['schemas']['SubmitAnswerRequest'];
export type AnswerEvaluationResponse = components['schemas']['AnswerEvaluationResponse'];
export type QuizLeaderboardResponse = components['schemas']['QuizLeaderboardResponse'];
export type UserStatsResponse = components['schemas']['UserStatsResponse'];
export type ProblemDetail = components['schemas']['ProblemDetail'];

export class AegisApiError extends Error {
  readonly status: number;
  readonly problem?: ProblemDetail;

  constructor(status: number, message: string, problem?: ProblemDetail) {
    super(message);
    this.name = 'AegisApiError';
    this.status = status;
    this.problem = problem;
  }
}

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '';

async function requestJson<T>(
  path: string,
  userDisplayName: string,
  init?: RequestInit,
): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      'X-Aegis-User': userDisplayName,
      ...(init?.headers ?? {}),
    },
  });

  if (!response.ok) {
    let problem: ProblemDetail | undefined;
    try {
      problem = (await response.json()) as ProblemDetail;
    } catch {
      // Non-JSON error body fallback
    }
    throw new AegisApiError(
      response.status,
      problem?.detail ?? problem?.title ?? `Request failed with HTTP ${response.status}`,
      problem,
    );
  }

  return (await response.json()) as T;
}

/**
 * Single typed API boundary generated directly from docs/api/openapi.yaml.
 * Note: User BYOK Gemini API keys NEVER pass through this client (ADR-002 Control #3).
 */
export const aegisApi = {
  listMyQuizzes(user: string): Promise<QuizSummary[]> {
    return requestJson('/api/v1/users/me/quizzes', user);
  },

  createQuiz(user: string, payload: CreateQuizRequest): Promise<QuizSummary> {
    return requestJson('/api/v1/quizzes', user, {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getQuizByShareCode(user: string, shareCode: string): Promise<QuizSummary> {
    return requestJson(`/api/v1/quizzes/${encodeURIComponent(shareCode.trim())}`, user);
  },

  startAttempt(user: string, quizId: string): Promise<AttemptSummary> {
    return requestJson(`/api/v1/quizzes/${encodeURIComponent(quizId)}/attempts`, user, {
      method: 'POST',
    });
  },

  startQuestion(user: string, attemptId: string, position: number): Promise<ActiveQuestionResponse> {
    return requestJson(
      `/api/v1/attempts/${encodeURIComponent(attemptId)}/questions/${position}/start`,
      user,
      { method: 'POST' },
    );
  },

  useLifeline(
    user: string,
    attemptId: string,
    position: number,
    type: LifelineType,
  ): Promise<LifelineResponse> {
    return requestJson(
      `/api/v1/attempts/${encodeURIComponent(attemptId)}/questions/${position}/lifelines/${type}`,
      user,
      { method: 'POST' },
    );
  },

  submitAnswer(
    user: string,
    attemptId: string,
    position: number,
    payload: SubmitAnswerRequest,
  ): Promise<AnswerEvaluationResponse> {
    return requestJson(
      `/api/v1/attempts/${encodeURIComponent(attemptId)}/questions/${position}/answer`,
      user,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      },
    );
  },

  getQuizLeaderboard(user: string, quizId: string): Promise<QuizLeaderboardResponse> {
    return requestJson(`/api/v1/quizzes/${encodeURIComponent(quizId)}/leaderboard`, user);
  },

  getMyStats(user: string): Promise<UserStatsResponse> {
    return requestJson('/api/v1/users/me/stats', user);
  },
};
