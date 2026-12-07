import { useCallback, useEffect, useState } from 'react';
import {
  Award,
  BarChart3,
  Check,
  CheckCircle2,
  Clock,
  Copy,
  KeyRound,
  Lightbulb,
  Play,
  RotateCcw,
  Shield,
  Sparkles,
  Split,
  Trophy,
  UserCircle2,
  Users,
  XCircle,
} from 'lucide-react';
import {
  aegisApi,
  AegisApiError,
  type ActiveQuestionResponse,
  type AnswerEvaluationResponse,
  type AttemptSummary,
  type Difficulty,
  type LifelineResponse,
  type LifelineType,
  type QuizLeaderboardResponse,
  type QuizSummary,
  type UserStatsResponse,
} from './api/client';
import {
  clearByokKey,
  generateQuizDraft,
  getStoredByokKey,
  saveByokKey,
} from './services/quizGenerator';
import { Badge, Button, Card, Input, ProgressBar } from './components/ui/primitives';
import { cn } from './lib/utils';

type View = 'hub' | 'play' | 'leaderboard' | 'stats';

const PERSONAS = ['Alex (Demo)', 'Sam (Challenger)'];
const OPTION_LABELS = ['A', 'B', 'C', 'D'];

function formatSeconds(ms: number): string {
  return `${(ms / 1000).toFixed(1)}s`;
}

function difficultyTone(d: Difficulty): 'emerald' | 'amber' | 'rose' {
  if (d === 'EASY') return 'emerald';
  if (d === 'MEDIUM') return 'amber';
  return 'rose';
}

export default function App() {
  const [view, setView] = useState<View>('hub');
  const [persona, setPersona] = useState<string>(PERSONAS[0]);
  const [quizzes, setQuizzes] = useState<QuizSummary[]>([]);
  const [stats, setStats] = useState<UserStatsResponse | null>(null);
  const [leaderboard, setLeaderboard] = useState<QuizLeaderboardResponse | null>(null);

  const [shareCodeInput, setShareCodeInput] = useState('');
  const [topicInput, setTopicInput] = useState('Zero-Trust Kubernetes & Cloud Run');
  const [difficultyInput, setDifficultyInput] = useState<Difficulty>('MEDIUM');
  const [countInput, setCountInput] = useState(4);

  const [byokOpen, setByokOpen] = useState(false);
  const [byokKey, setByokKey] = useState<string>(() => getStoredByokKey());
  const [byokDraft, setByokDraft] = useState<string>(() => getStoredByokKey());

  const [attempt, setAttempt] = useState<AttemptSummary | null>(null);
  const [question, setQuestion] = useState<ActiveQuestionResponse | null>(null);
  const [evaluation, setEvaluation] = useState<AnswerEvaluationResponse | null>(null);
  const [lifelinesUsed, setLifelinesUsed] = useState<LifelineType[]>([]);
  const [eliminatedIndices, setEliminatedIndices] = useState<number[]>([]);
  const [audienceStats, setAudienceStats] = useState<number[] | null>(null);
  const [expertHint, setExpertHint] = useState<string | null>(null);
  const [remainingMs, setRemainingMs] = useState<number>(30_000);
  const [cumulativeScore, setCumulativeScore] = useState<number>(0);

  const [busy, setBusy] = useState(false);
  const [copiedCode, setCopiedCode] = useState<string | null>(null);
  const [errorBanner, setErrorBanner] = useState<string | null>(null);
  const [infoBanner, setInfoBanner] = useState<string | null>(null);

  const refreshHub = useCallback(async () => {
    try {
      const [quizList, userStats] = await Promise.all([
        aegisApi.listMyQuizzes(persona),
        aegisApi.getMyStats(persona),
      ]);
      setQuizzes(quizList);
      setStats(userStats);
    } catch (err) {
      setErrorBanner(err instanceof Error ? err.message : 'Unable to reach Aegis API.');
    }
  }, [persona]);

  useEffect(() => {
    void refreshHub();
  }, [refreshHub]);

  // Smooth client-side countdown synced to server expiresAt (server stays authoritative)
  useEffect(() => {
    if (view !== 'play' || !question || evaluation) return;
    const deadlineMs = Date.parse(question.expiresAt);
    const tick = () => setRemainingMs(Math.max(0, deadlineMs - Date.now()));
    tick();
    const id = window.setInterval(tick, 100);
    return () => window.clearInterval(id);
  }, [view, question, evaluation]);

  const clearRoundAssistState = () => {
    setEvaluation(null);
    setLifelinesUsed([]);
    setEliminatedIndices([]);
    setAudienceStats(null);
    setExpertHint(null);
  };

  const loadQuestion = async (activeAttempt: AttemptSummary, position: number) => {
    clearRoundAssistState();
    const activeQ = await aegisApi.startQuestion(persona, activeAttempt.attemptId, position);
    setQuestion(activeQ);
    setRemainingMs(activeQ.ttlSeconds * 1000);
  };

  const handleStartQuiz = async (quizId: string) => {
    setBusy(true);
    setErrorBanner(null);
    setInfoBanner(null);
    try {
      const createdAttempt = await aegisApi.startAttempt(persona, quizId);
      setAttempt(createdAttempt);
      setCumulativeScore(0);
      await loadQuestion(createdAttempt, 0);
      setView('play');
    } catch (err) {
      setErrorBanner(err instanceof Error ? err.message : 'Failed to start quiz.');
    } finally {
      setBusy(false);
    }
  };

  const handleJoinByCode = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!shareCodeInput.trim()) return;
    setBusy(true);
    setErrorBanner(null);
    try {
      const summary = await aegisApi.getQuizByShareCode(persona, shareCodeInput);
      setShareCodeInput('');
      await handleStartQuiz(summary.quizId);
    } catch (err) {
      setErrorBanner(err instanceof AegisApiError ? err.message : 'Share code not found.');
      setBusy(false);
    }
  };

  const handleGenerateQuiz = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setErrorBanner(null);
    setInfoBanner(null);
    try {
      const draft = await generateQuizDraft(topicInput, difficultyInput, countInput);
      const saved = await aegisApi.createQuiz(persona, draft);
      setInfoBanner(
        `Quiz saved immutably! Share code ${saved.shareCode} is ready — challengers need zero API key to play.`,
      );
      await refreshHub();
      await handleStartQuiz(saved.quizId);
    } catch (err) {
      setErrorBanner(err instanceof Error ? err.message : 'Quiz generation failed.');
      setBusy(false);
    }
  };

  const handleLifeline = async (type: LifelineType) => {
    if (!attempt || !question || evaluation || lifelinesUsed.includes(type)) return;
    setBusy(true);
    setErrorBanner(null);
    try {
      const res: LifelineResponse = await aegisApi.useLifeline(
        persona,
        attempt.attemptId,
        question.position,
        type,
      );
      setLifelinesUsed(res.lifelinesUsed);
      if (res.eliminatedIndices) setEliminatedIndices(res.eliminatedIndices);
      if (res.audiencePercentages) setAudienceStats(res.audiencePercentages);
      if (res.expertHint) setExpertHint(res.expertHint);
    } catch (err) {
      setErrorBanner(err instanceof Error ? err.message : 'Lifeline unavailable.');
    } finally {
      setBusy(false);
    }
  };

  const handleSubmitAnswer = useCallback(
    async (selectedOptionIndex: number) => {
      if (!attempt || !question || evaluation || busy) return;
      if (eliminatedIndices.includes(selectedOptionIndex)) return;
      setBusy(true);
      setErrorBanner(null);
      try {
        const result = await aegisApi.submitAnswer(
          persona,
          attempt.attemptId,
          question.position,
          { roundToken: question.roundToken, selectedOptionIndex },
        );
        setEvaluation(result);
        setCumulativeScore(result.cumulativeScore);
        if (result.attemptCompleted) {
          void refreshHub();
        }
      } catch (err) {
        setErrorBanner(err instanceof Error ? err.message : 'Answer submission rejected.');
      } finally {
        setBusy(false);
      }
    },
    [attempt, question, evaluation, busy, eliminatedIndices, persona, refreshHub],
  );

  // Accessible keyboard shortcuts 1-4 while answering
  useEffect(() => {
    if (view !== 'play' || !question || evaluation) return;
    const onKeyDown = (event: KeyboardEvent) => {
      const idx = Number(event.key) - 1;
      if (idx >= 0 && idx <= 3 && !eliminatedIndices.includes(idx)) {
        void handleSubmitAnswer(idx);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [view, question, evaluation, eliminatedIndices, handleSubmitAnswer]);

  const handleNextOrFinish = async () => {
    if (!attempt || !question || !evaluation) return;
    if (evaluation.attemptCompleted) {
      await openLeaderboard(attempt.quizId);
      return;
    }
    setBusy(true);
    setErrorBanner(null);
    try {
      await loadQuestion(attempt, question.position + 1);
    } catch (err) {
      setErrorBanner(err instanceof Error ? err.message : 'Failed to load next question.');
    } finally {
      setBusy(false);
    }
  };

  const openLeaderboard = async (quizId: string) => {
    setBusy(true);
    setErrorBanner(null);
    try {
      const lb = await aegisApi.getQuizLeaderboard(persona, quizId);
      setLeaderboard(lb);
      setView('leaderboard');
    } catch (err) {
      setErrorBanner(err instanceof Error ? err.message : 'Unable to load leaderboard.');
    } finally {
      setBusy(false);
    }
  };

  const handleCopyCode = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code);
      setCopiedCode(code);
      setTimeout(() => setCopiedCode(null), 1800);
    } catch {
      setInfoBanner(`Share code: ${code}`);
    }
  };

  const handleSaveByok = (e: React.FormEvent) => {
    e.preventDefault();
    saveByokKey(byokDraft);
    setByokKey(getStoredByokKey());
    setByokOpen(false);
  };

  const handleClearByok = () => {
    clearByokKey();
    setByokKey('');
    setByokDraft('');
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100">
      {/* Top Bar */}
      <header className="sticky top-0 z-20 border-b border-slate-800/80 bg-slate-950/90 backdrop-blur-md">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-3 px-4 py-3">
          <button
            onClick={() => {
              setView('hub');
              void refreshHub();
            }}
            className="flex items-center gap-2.5 text-left cursor-pointer"
          >
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-indigo-500/20 border border-indigo-500/40 text-indigo-400">
              <Shield className="h-5 w-5" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <span className="font-semibold tracking-tight text-white">Aegis Trivia Engine</span>
                <Badge tone="indigo">Demo 1 • Contract-First</Badge>
              </div>
              <p className="text-xs text-slate-400">
                Zero-Trust Study Buddy & Shareable Timed Challenges
              </p>
            </div>
          </button>

          <div className="flex flex-wrap items-center gap-2">
            <Button
              variant={view === 'hub' ? 'secondary' : 'ghost'}
              size="sm"
              onClick={() => {
                setView('hub');
                void refreshHub();
              }}
            >
              Hub
            </Button>
            <Button
              variant={view === 'stats' ? 'secondary' : 'ghost'}
              size="sm"
              onClick={() => {
                setView('stats');
                void refreshHub();
              }}
            >
              <BarChart3 className="h-3.5 w-3.5" />
              My Stats
            </Button>

            {/* Demo 1 Persona Switcher */}
            <div className="flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-900 px-2.5 py-1">
              <UserCircle2 className="h-4 w-4 text-indigo-400" />
              <select
                aria-label="Active demo player persona"
                value={persona}
                onChange={(e) => {
                  setPersona(e.target.value);
                  setView('hub');
                }}
                className="bg-transparent text-xs font-medium text-slate-200 focus:outline-none cursor-pointer"
              >
                {PERSONAS.map((p) => (
                  <option key={p} value={p} className="bg-slate-900 text-slate-100">
                    {p}
                  </option>
                ))}
              </select>
            </div>

            <Button
              variant={byokKey ? 'secondary' : 'outline'}
              size="sm"
              onClick={() => setByokOpen((v) => !v)}
            >
              <KeyRound className="h-3.5 w-3.5 text-amber-400" />
              {byokKey ? 'BYOK Key Loaded' : 'BYOK Key'}
            </Button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-5xl px-4 py-6 space-y-5">
        {/* BYOK Key Drawer (ADR-002 Control #3) */}
        {byokOpen && (
          <Card className="p-4 border-amber-500/30 bg-slate-900">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <h2 className="text-sm font-semibold text-white flex items-center gap-2">
                  <KeyRound className="h-4 w-4 text-amber-400" />
                  Bring-Your-Own-Key (BYOK) Isolation — sessionStorage Only
                </h2>
                <p className="mt-1 text-xs text-slate-400">
                  Stored strictly in volatile browser <code>sessionStorage</code> (wiped on tab
                  close) and never transmitted to the Aegis Spring Boot backend. In Demo 1, quiz
                  generation works immediately with zero key via the simulated generator.
                </p>
              </div>
              <Badge tone={byokKey ? 'emerald' : 'amber'}>
                {byokKey ? 'Key in sessionStorage' : 'Demo Generator Active'}
              </Badge>
            </div>
            <form onSubmit={handleSaveByok} className="mt-3 flex flex-wrap items-center gap-2">
              <Input
                type="password"
                placeholder="AIza... (optional Gemini API key)"
                value={byokDraft}
                onChange={(e) => setByokDraft(e.target.value)}
                className="max-w-md"
              />
              <Button type="submit" size="sm">
                Save to sessionStorage
              </Button>
              {byokKey && (
                <Button type="button" variant="danger" size="sm" onClick={handleClearByok}>
                  Clear Key
                </Button>
              )}
            </form>
          </Card>
        )}

        {/* Global Error / Info Banners */}
        {errorBanner && (
          <div className="flex items-center justify-between rounded-lg border border-rose-500/40 bg-rose-950/50 px-4 py-3 text-sm text-rose-200">
            <span>{errorBanner}</span>
            <button
              onClick={() => setErrorBanner(null)}
              className="text-xs underline hover:text-white cursor-pointer"
            >
              Dismiss
            </button>
          </div>
        )}
        {infoBanner && (
          <div className="flex items-center justify-between rounded-lg border border-emerald-500/40 bg-emerald-950/50 px-4 py-3 text-sm text-emerald-200">
            <span>{infoBanner}</span>
            <button
              onClick={() => setInfoBanner(null)}
              className="text-xs underline hover:text-white cursor-pointer"
            >
              Dismiss
            </button>
          </div>
        )}

        {/* ================= HUB VIEW ================= */}
        {view === 'hub' && (
          <div className="space-y-6">
            <div className="grid gap-5 md:grid-cols-2">
              {/* Join by Share Code */}
              <Card className="p-5 flex flex-col justify-between">
                <div>
                  <div className="flex items-center justify-between">
                    <h2 className="text-base font-semibold text-white">Join by Share Code</h2>
                    <Badge tone="emerald">Zero API Key Needed</Badge>
                  </div>
                  <p className="mt-1.5 text-xs text-slate-400">
                    Enter a friend&apos;s quiz code to play the exact same persisted assessment
                    against the server-authoritative timer and per-quiz leaderboard.
                  </p>
                  <form onSubmit={handleJoinByCode} className="mt-4 flex gap-2">
                    <Input
                      placeholder="e.g. AEGIS-ZT42 or AEGIS-JV25"
                      value={shareCodeInput}
                      onChange={(e) => setShareCodeInput(e.target.value.toUpperCase())}
                    />
                    <Button type="submit" disabled={busy || !shareCodeInput.trim()}>
                      <Play className="h-4 w-4" />
                      Join
                    </Button>
                  </form>
                </div>
                <div className="mt-4 flex flex-wrap items-center gap-2 text-xs text-slate-400">
                  <span>Try seeded codes:</span>
                  {['AEGIS-ZT42', 'AEGIS-JV25'].map((code) => (
                    <button
                      key={code}
                      type="button"
                      onClick={() => setShareCodeInput(code)}
                      className="rounded border border-slate-700 bg-slate-800/80 px-2 py-0.5 font-mono text-indigo-300 hover:border-indigo-500 cursor-pointer"
                    >
                      {code}
                    </button>
                  ))}
                </div>
              </Card>

              {/* Generate New Quiz */}
              <Card className="p-5">
                <div className="flex items-center justify-between">
                  <h2 className="text-base font-semibold text-white flex items-center gap-1.5">
                    <Sparkles className="h-4 w-4 text-indigo-400" />
                    Generate New Quiz
                  </h2>
                  <Badge tone="indigo">Mints Share Code</Badge>
                </div>
                <form onSubmit={handleGenerateQuiz} className="mt-3 space-y-3">
                  <div>
                    <label className="block text-xs font-medium text-slate-400 mb-1">
                      Study Topic or Certification Domain
                    </label>
                    <Input
                      value={topicInput}
                      onChange={(e) => setTopicInput(e.target.value)}
                      placeholder="e.g. AWS IAM & VPC Networking"
                      required
                    />
                  </div>
                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <label className="block text-xs font-medium text-slate-400 mb-1">
                        Difficulty
                      </label>
                      <select
                        value={difficultyInput}
                        onChange={(e) => setDifficultyInput(e.target.value as Difficulty)}
                        className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-slate-100 focus:border-indigo-500 focus:outline-none"
                      >
                        <option value="EASY">EASY</option>
                        <option value="MEDIUM">MEDIUM</option>
                        <option value="HARD">HARD</option>
                      </select>
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-400 mb-1">
                        Questions ({countInput})
                      </label>
                      <input
                        type="range"
                        min={3}
                        max={8}
                        value={countInput}
                        onChange={(e) => setCountInput(Number(e.target.value))}
                        className="mt-2 w-full accent-indigo-500"
                      />
                    </div>
                  </div>
                  <Button type="submit" disabled={busy} className="w-full">
                    <Sparkles className="h-4 w-4" />
                    {busy ? 'Generating & Persisting...' : 'Generate, Save & Play'}
                  </Button>
                </form>
              </Card>
            </div>

            {/* Quiz Library & Replay */}
            <section className="space-y-3">
              <div className="flex items-center justify-between">
                <h2 className="text-base font-semibold text-white">
                  Saved Quizzes & Replays ({quizzes.length})
                </h2>
                <span className="text-xs text-slate-400">
                  Switch persona in the top bar to test Creator vs. Challenger fairness
                </span>
              </div>

              <div className="grid gap-4 md:grid-cols-2">
                {quizzes.map((q) => (
                  <Card key={q.quizId} className="p-4 flex flex-col justify-between gap-4">
                    <div>
                      <div className="flex items-start justify-between gap-2">
                        <h3 className="font-semibold text-white leading-snug">{q.topic}</h3>
                        <Badge tone={difficultyTone(q.difficulty)}>{q.difficulty}</Badge>
                      </div>
                      <div className="mt-2 flex flex-wrap items-center gap-2 text-xs text-slate-400">
                        <span>{q.questionCount} questions</span>
                        <span>•</span>
                        <span>By {q.creatorDisplayName}</span>
                        <span>•</span>
                        <button
                          type="button"
                          onClick={() => void handleCopyCode(q.shareCode)}
                          className="inline-flex items-center gap-1 font-mono text-indigo-300 hover:text-indigo-200 cursor-pointer"
                          title="Copy Share Code"
                        >
                          {q.shareCode}
                          {copiedCode === q.shareCode ? (
                            <Check className="h-3 w-3 text-emerald-400" />
                          ) : (
                            <Copy className="h-3 w-3" />
                          )}
                        </button>
                      </div>
                    </div>

                    <div className="flex items-center gap-2">
                      <Button
                        size="sm"
                        disabled={busy}
                        onClick={() => void handleStartQuiz(q.quizId)}
                        className="flex-1"
                      >
                        <Play className="h-3.5 w-3.5" />
                        Play / Replay
                      </Button>
                      <Button
                        size="sm"
                        variant="outline"
                        disabled={busy}
                        onClick={() => void openLeaderboard(q.quizId)}
                      >
                        <Trophy className="h-3.5 w-3.5 text-amber-400" />
                        Leaderboard
                      </Button>
                    </div>
                  </Card>
                ))}
              </div>
            </section>
          </div>
        )}

        {/* ================= TIMED PLAY VIEW ================= */}
        {view === 'play' && attempt && question && (
          <div className="space-y-4">
            {/* Attempt Header */}
            <Card className="p-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="font-semibold text-white">{attempt.topic}</h2>
                    <Badge tone={difficultyTone(attempt.difficulty)}>{attempt.difficulty}</Badge>
                    <Badge tone={attempt.attemptNumber === 1 ? 'emerald' : 'amber'}>
                      {attempt.attemptNumber === 1
                        ? 'Attempt #1 • Leaderboard Eligible'
                        : `Replay #${attempt.attemptNumber} • Personal Stats Only`}
                    </Badge>
                    {attempt.creatorRun && <Badge tone="neutral">Creator Run</Badge>}
                  </div>
                  <p className="mt-1 text-xs text-slate-400">
                    Share Code: <span className="font-mono text-indigo-300">{attempt.shareCode}</span>{' '}
                    • Answers stripped server-side until submission
                  </p>
                </div>

                <div className="flex items-center gap-4 text-right">
                  <div>
                    <div className="text-xs text-slate-400">Question</div>
                    <div className="text-sm font-semibold text-white">
                      {question.position + 1} / {question.totalQuestions}
                    </div>
                  </div>
                  <div>
                    <div className="text-xs text-slate-400">Score</div>
                    <div className="text-sm font-semibold text-indigo-300">{cumulativeScore} pts</div>
                  </div>
                </div>
              </div>

              <div className="mt-4 space-y-1.5">
                <div className="flex items-center justify-between text-xs">
                  <span className="inline-flex items-center gap-1 text-slate-400">
                    <Clock className="h-3.5 w-3.5" />
                    Server-Authoritative TTL Timer
                  </span>
                  <span
                    className={cn(
                      'font-mono font-semibold',
                      remainingMs < 7000 ? 'text-rose-400' : 'text-slate-200',
                    )}
                  >
                    {(remainingMs / 1000).toFixed(1)}s
                  </span>
                </div>
                <ProgressBar
                  value={remainingMs}
                  max={question.ttlSeconds * 1000}
                  danger={remainingMs < 7000}
                />
              </div>
            </Card>

            {/* Lifelines Bar */}
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-xs font-medium text-slate-400">
                Suggestions (diminish question score):
              </span>
              <div className="flex flex-wrap gap-2">
                <Button
                  size="sm"
                  variant="outline"
                  disabled={busy || Boolean(evaluation) || lifelinesUsed.includes('FIFTY_FIFTY')}
                  onClick={() => void handleLifeline('FIFTY_FIFTY')}
                >
                  <Split className="h-3.5 w-3.5 text-indigo-400" />
                  50:50 (-25%)
                </Button>
                <Button
                  size="sm"
                  variant="outline"
                  disabled={busy || Boolean(evaluation) || lifelinesUsed.includes('AUDIENCE')}
                  onClick={() => void handleLifeline('AUDIENCE')}
                >
                  <Users className="h-3.5 w-3.5 text-emerald-400" />
                  Audience (-25%)
                </Button>
                <Button
                  size="sm"
                  variant="outline"
                  disabled={busy || Boolean(evaluation) || lifelinesUsed.includes('EXPERT')}
                  onClick={() => void handleLifeline('EXPERT')}
                >
                  <Lightbulb className="h-3.5 w-3.5 text-amber-400" />
                  Expert Advice (-35%)
                </Button>
              </div>
            </div>

            {/* Lifeline Callouts */}
            {expertHint && (
              <Card className="p-4 border-amber-500/40 bg-amber-950/20">
                <div className="flex items-start gap-2.5 text-sm text-amber-200">
                  <Lightbulb className="h-4 w-4 mt-0.5 shrink-0 text-amber-400" />
                  <div>
                    <span className="font-semibold">Expert Advice: </span>
                    {expertHint}
                  </div>
                </div>
              </Card>
            )}

            {audienceStats && (
              <Card className="p-4 border-emerald-500/30 bg-slate-900">
                <div className="text-xs font-semibold text-emerald-300 mb-2">
                  Audience Poll Distribution (Computed Server-Side)
                </div>
                <div className="grid grid-cols-4 gap-3">
                  {audienceStats.map((pct, i) => (
                    <div key={i} className="space-y-1">
                      <div className="flex justify-between text-xs font-mono text-slate-300">
                        <span>{OPTION_LABELS[i]}</span>
                        <span>{pct}%</span>
                      </div>
                      <ProgressBar value={pct} max={100} />
                    </div>
                  ))}
                </div>
              </Card>
            )}

            {/* Question Card & Options */}
            <Card className="p-6 space-y-5">
              <h3 className="text-lg font-semibold leading-relaxed text-white">
                {question.prompt}
              </h3>

              <div className="grid gap-3">
                {question.options.map((option, idx) => {
                  const isEliminated = eliminatedIndices.includes(idx);
                  const isSelected = evaluation?.selectedOptionIndex === idx;
                  const isCorrectOpt = evaluation?.correctOptionIndex === idx;

                  let stateClasses =
                    'border-slate-700 bg-slate-950/70 hover:border-indigo-500/70 hover:bg-slate-900';
                  if (isEliminated && !evaluation) {
                    stateClasses = 'border-slate-800/60 bg-slate-950/30 opacity-35 line-through';
                  } else if (evaluation && isCorrectOpt) {
                    stateClasses = 'border-emerald-500 bg-emerald-950/40';
                  } else if (evaluation && isSelected && !isCorrectOpt) {
                    stateClasses = 'border-rose-500 bg-rose-950/40';
                  }

                  return (
                    <button
                      key={idx}
                      type="button"
                      disabled={busy || Boolean(evaluation) || isEliminated}
                      onClick={() => void handleSubmitAnswer(idx)}
                      className={cn(
                        'w-full rounded-xl border p-4 text-left transition-all cursor-pointer disabled:cursor-default',
                        stateClasses,
                      )}
                    >
                      <div className="flex items-start gap-3">
                        <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-md border border-slate-700 bg-slate-900 font-mono text-xs font-semibold text-slate-300">
                          {OPTION_LABELS[idx]}
                        </span>
                        <div className="flex-1 space-y-1">
                          <div className="text-sm font-medium text-slate-100">{option}</div>
                          {evaluation && (
                            <p
                              className={cn(
                                'text-xs leading-relaxed',
                                isCorrectOpt ? 'text-emerald-300' : 'text-slate-400',
                              )}
                            >
                              {evaluation.optionRationales[idx]}
                            </p>
                          )}
                        </div>
                        {evaluation && isCorrectOpt && (
                          <CheckCircle2 className="h-5 w-5 shrink-0 text-emerald-400" />
                        )}
                        {evaluation && isSelected && !isCorrectOpt && (
                          <XCircle className="h-5 w-5 shrink-0 text-rose-400" />
                        )}
                      </div>
                    </button>
                  );
                })}
              </div>

              {!evaluation && (
                <p className="text-xs text-slate-500">
                  Tip: Press keys <kbd className="rounded bg-slate-800 px-1.5 py-0.5">1</kbd>–
                  <kbd className="rounded bg-slate-800 px-1.5 py-0.5">4</kbd> to answer quickly for
                  up to +50 speed bonus points.
                </p>
              )}

              {/* Post-Answer Evaluation & Explanation */}
              {evaluation && (
                <div className="rounded-xl border border-slate-700 bg-slate-950 p-4 space-y-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      {evaluation.correct ? (
                        <Badge tone="emerald">Correct • +{evaluation.scoreAwarded} pts</Badge>
                      ) : evaluation.timedOut ? (
                        <Badge tone="rose">Server TTL Expired • 0 pts</Badge>
                      ) : (
                        <Badge tone="rose">Incorrect • 0 pts</Badge>
                      )}
                      <span className="text-xs text-slate-400">
                        Answered in {formatSeconds(evaluation.elapsedMs)}
                      </span>
                    </div>
                    <Button size="md" onClick={() => void handleNextOrFinish()}>
                      {evaluation.attemptCompleted ? 'View Results & Leaderboard' : 'Next Question →'}
                    </Button>
                  </div>
                  <p className="text-sm text-slate-200 leading-relaxed">
                    <span className="font-semibold text-indigo-300">Why: </span>
                    {evaluation.correctExplanation}
                  </p>
                </div>
              )}
            </Card>
          </div>
        )}

        {/* ================= LEADERBOARD VIEW ================= */}
        {view === 'leaderboard' && leaderboard && (
          <Card className="p-6 space-y-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <div className="flex items-center gap-2">
                  <Trophy className="h-5 w-5 text-amber-400" />
                  <h2 className="text-lg font-semibold text-white">
                    Per-Quiz Leaderboard — {leaderboard.topic}
                  </h2>
                </div>
                <p className="mt-1 text-xs text-slate-400">
                  Ranks each player&apos;s <strong>first blind verified attempt</strong> only
                  (replays update Personal Stats without overwriting leaderboard fairness).
                </p>
              </div>
              <div className="flex gap-2">
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => void handleCopyCode(leaderboard.shareCode)}
                >
                  <Copy className="h-3.5 w-3.5" />
                  {copiedCode === leaderboard.shareCode ? 'Copied!' : leaderboard.shareCode}
                </Button>
                <Button size="sm" onClick={() => void handleStartQuiz(leaderboard.quizId)}>
                  <RotateCcw className="h-3.5 w-3.5" />
                  Replay Quiz
                </Button>
              </div>
            </div>

            {leaderboard.entries.length === 0 ? (
              <p className="text-sm text-slate-400">No verified first-run entries yet.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-800 text-xs uppercase text-slate-400">
                    <tr>
                      <th className="py-2 pr-4">Rank</th>
                      <th className="py-2 pr-4">Player</th>
                      <th className="py-2 pr-4">Score</th>
                      <th className="py-2 pr-4">Accuracy</th>
                      <th className="py-2">Time</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800/70">
                    {leaderboard.entries.map((entry) => (
                      <tr key={`${entry.rank}-${entry.displayName}`} className="hover:bg-slate-800/30">
                        <td className="py-3 pr-4 font-mono font-semibold text-amber-300">
                          #{entry.rank}
                        </td>
                        <td className="py-3 pr-4">
                          <div className="flex items-center gap-2">
                            <span className="font-medium text-white">{entry.displayName}</span>
                            {entry.creatorRun && <Badge tone="neutral">Creator</Badge>}
                          </div>
                        </td>
                        <td className="py-3 pr-4 font-mono font-semibold text-indigo-300">
                          {entry.totalScore} pts
                        </td>
                        <td className="py-3 pr-4 text-slate-300">
                          {entry.correctCount} / {entry.totalQuestions}
                        </td>
                        <td className="py-3 font-mono text-slate-400">
                          {formatSeconds(entry.totalElapsedMs)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
        )}

        {/* ================= PERSONAL STATS VIEW ================= */}
        {view === 'stats' && stats && (
          <div className="space-y-5">
            <div className="grid gap-4 sm:grid-cols-4">
              <Card className="p-4">
                <div className="text-xs text-slate-400">Completed Attempts</div>
                <div className="mt-1 text-2xl font-bold text-white">{stats.totalAttempts}</div>
              </Card>
              <Card className="p-4">
                <div className="text-xs text-slate-400">Questions Answered</div>
                <div className="mt-1 text-2xl font-bold text-white">
                  {stats.totalQuestionsAnswered}
                </div>
              </Card>
              <Card className="p-4">
                <div className="text-xs text-slate-400">Accuracy</div>
                <div className="mt-1 text-2xl font-bold text-emerald-400">
                  {stats.accuracyPercent}%
                </div>
              </Card>
              <Card className="p-4">
                <div className="text-xs text-slate-400">Average Score</div>
                <div className="mt-1 text-2xl font-bold text-indigo-300">
                  {stats.averageScore} pts
                </div>
              </Card>
            </div>

            <Card className="p-6 space-y-4">
              <div className="flex items-center gap-2">
                <Award className="h-5 w-5 text-indigo-400" />
                <h2 className="text-base font-semibold text-white">
                  Personal Replay & Speed-Run History — {stats.displayName}
                </h2>
              </div>

              {stats.quizHistory.length === 0 ? (
                <p className="text-sm text-slate-400">
                  Complete any quiz from the Hub to populate your event-driven personal telemetry.
                </p>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-slate-800 text-xs uppercase text-slate-400">
                      <tr>
                        <th className="py-2 pr-4">Topic</th>
                        <th className="py-2 pr-4">Share Code</th>
                        <th className="py-2 pr-4">Runs</th>
                        <th className="py-2 pr-4">Personal Best</th>
                        <th className="py-2 pr-4">Fastest Run</th>
                        <th className="py-2">Action</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-800/70">
                      {stats.quizHistory.map((row) => (
                        <tr key={row.quizId} className="hover:bg-slate-800/30">
                          <td className="py-3 pr-4 font-medium text-white">{row.topic}</td>
                          <td className="py-3 pr-4 font-mono text-indigo-300">{row.shareCode}</td>
                          <td className="py-3 pr-4 text-slate-300">{row.attemptsCount}</td>
                          <td className="py-3 pr-4 font-mono text-emerald-300">
                            {row.bestScore} pts
                          </td>
                          <td className="py-3 pr-4 font-mono text-slate-400">
                            {formatSeconds(row.fastestElapsedMs)}
                          </td>
                          <td className="py-3">
                            <Button
                              size="sm"
                              variant="outline"
                              onClick={() => void handleStartQuiz(row.quizId)}
                            >
                              <RotateCcw className="h-3.5 w-3.5" />
                              Replay
                            </Button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Card>
          </div>
        )}
      </main>
    </div>
  );
}
