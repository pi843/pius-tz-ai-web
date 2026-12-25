export type SlipHorizonId = "24h" | "48h" | "7d";
export type MatchStatus = "PENDING" | "IN_PLAY" | "SETTLED_WON" | "SETTLED_LOST";
export type SlipOutcome = "PENDING" | "WON" | "LOST";

export interface RawFixture {
  fixtureId: string;
  provider: "API-Football" | "Sportmonks";
  match: string;
  league: string;
  kickoffIso: string;
  statusShort: string;
  homeGoals: number | null;
  awayGoals: number | null;
  hasOdds: boolean;
  hasForm: boolean;
  hasH2h: boolean;
  hasInjuries: boolean;
  hasXgOrGoals: boolean;
}

export interface ScoredCandidate {
  match: string;
  league: string;
  horizonId: SlipHorizonId;
  market: string;
  estOdds: string;
  estProbability: string;
  apiSource: string;
  rationale: string;
  status: string;
  matchStatus: MatchStatus;
  inConfidenceBand: boolean;
  kickoffWindow: string;
  finalScore: string;
  postMortemNote: string;
  compositeScore: number;
  passed: boolean;
}

const BLOCKED_MARKETS = [
  "BTTS", "BOTH TEAMS", "GG", "NG", "CORRECT SCORE",
  "ASIAN", "HANDICAP", "CORNER", "CARD", "BOOKING",
  "PLAYER PROP", "GOALSCORER", "UNDER ",
];

const POPULAR_LEAGUE_HINTS = [
  "premier league", "la liga", "serie a", "bundesliga", "ligue 1",
  "champions league", "europa league", "eredivisie", "primeira liga",
  "nbc premier", "mls", "championship",
];

export function sanitizeMarket(raw: string): string {
  const upper = raw.toUpperCase();
  if (BLOCKED_MARKETS.some((term) => upper.includes(term))) {
    return "SKIP / DATA NEEDED";
  }
  if (
    upper.includes("1X2") ||
    upper.includes("1X") ||
    upper.includes("2X") ||
    upper.includes("OVER 0.5") ||
    upper.includes("OVER 1.5")
  ) {
    return raw.trim();
  }
  return "SKIP / DATA NEEDED";
}

const FINISHED_OR_VOID_STATUSES = [
  "FT", "AET", "PEN", "AWD", "WO", "CANC", "PST", "ABD", "SUSP", "INT",
  "FINISHED", "CANCELLED", "POSTPONED", "ABANDONED",
];

export function isFinishedOrVoidStatus(shortStatus: string): boolean {
  return FINISHED_OR_VOID_STATUSES.includes(shortStatus.toUpperCase().trim());
}

export function mapProviderStatus(shortStatus: string): MatchStatus {
  const s = shortStatus.toUpperCase().trim();
  if (["1H", "HT", "2H", "ET", "BT", "P", "INPLAY", "IN_PLAY", "LIVE"].includes(s)) {
    return "IN_PLAY";
  }
  if (["FT", "AET", "PEN"].includes(s)) {
    return "SETTLED_WON"; // Caller overrides to SETTLED_LOST after evaluating the selected market.
  }
  return "PENDING";
}

export function evaluateSettledMarket(
  market: string,
  homeGoals: number,
  awayGoals: number
): { won: boolean; note: string } {
  const upper = market.toUpperCase();
  const total = homeGoals + awayGoals;
  const ft = `${homeGoals}-${awayGoals}`;

  if (upper.includes("OVER 0.5")) {
    return total > 0
      ? { won: true, note: `Over 0.5 cleared (${ft}).` }
      : { won: false, note: `Goalless draw (${ft}) broke Over 0.5.` };
  }
  if (upper.includes("OVER 1.5")) {
    return total >= 2
      ? { won: true, note: `Over 1.5 cleared (${ft}).` }
      : { won: false, note: `Low-scoring result (${ft}) broke Over 1.5.` };
  }
  if (upper.includes("1X2 (HOME")) {
    return homeGoals > awayGoals
      ? { won: true, note: `Home favorite won (${ft}).` }
      : { won: false, note: `Home favorite failed to win (${ft}).` };
  }
  if (upper.includes("1X2 (AWAY")) {
    return awayGoals > homeGoals
      ? { won: true, note: `Away favorite won (${ft}).` }
      : { won: false, note: `Away favorite failed to win (${ft}).` };
  }
  if (upper.includes("1X")) {
    return homeGoals >= awayGoals
      ? { won: true, note: `1X Double Chance held (${ft}).` }
      : { won: false, note: `Away win (${ft}) broke 1X Double Chance.` };
  }
  if (upper.includes("2X")) {
    return awayGoals >= homeGoals
      ? { won: true, note: `2X Double Chance held (${ft}).` }
      : { won: false, note: `Home win (${ft}) broke 2X Double Chance.` };
  }
  return { won: true, note: `Settled (${ft}).` };
}

const EAT_TZ = "Africa/Dar_es_Salaam";

export function formatKickoffEat(iso: string): string {
  if (!iso) return "MISSING_API_FIELD";
  const parsed = Date.parse(iso);
  if (Number.isNaN(parsed)) return iso.slice(0, 80);
  const formatted = new Intl.DateTimeFormat("en-GB", {
    timeZone: EAT_TZ,
    day: "2-digit",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  }).format(new Date(parsed));
  return `${formatted.replace(",", " •")} EAT`;
}

export function evaluateHorizonEat(iso: string, nowMs = Date.now()): SlipHorizonId | null {
  if (!iso) return null;
  const parsed = Date.parse(iso);
  if (Number.isNaN(parsed)) return null;
  const diffHours = (parsed - nowMs) / 3_600_000;
  if (diffHours < 0) return null;
  if (diffHours <= 24) return "24h";
  if (diffHours <= 48) return "48h";
  if (diffHours <= 168) return "7d";
  return null;
}

export function scoreAndFilterPool(rawFixtures: RawFixture[], nowMs = Date.now()): {
  matchesProcessed: number;
  passedCount: number;
  skippedCount: number;
  candidates: ScoredCandidate[];
} {
  const byKey = new Map<string, RawFixture & { reconciled: boolean }>();

  for (const fx of rawFixtures) {
    const key = fx.match.toLowerCase().replace(/[^a-z0-9]/g, "");
    if (!key) continue;
    const prev = byKey.get(key);
    if (!prev) {
      byKey.set(key, { ...fx, reconciled: false });
    } else {
      byKey.set(key, {
        ...prev,
        league: prev.league || fx.league,
        kickoffIso: prev.kickoffIso || fx.kickoffIso,
        statusShort: prev.statusShort || fx.statusShort,
        hasOdds: prev.hasOdds || fx.hasOdds,
        hasForm: prev.hasForm || fx.hasForm,
        hasH2h: prev.hasH2h || fx.hasH2h,
        hasInjuries: prev.hasInjuries || fx.hasInjuries,
        hasXgOrGoals: prev.hasXgOrGoals || fx.hasXgOrGoals,
        reconciled: prev.provider !== fx.provider || prev.reconciled,
      });
    }
  }

  const deduped = Array.from(byKey.values()).slice(0, 100);
  const scored: ScoredCandidate[] = deduped.map((fx) => {
    const isPopular = POPULAR_LEAGUE_HINTS.some((h) => fx.league.toLowerCase().includes(h));
    let score = 40;
    if (fx.reconciled) score += 16;
    if (fx.hasForm) score += 14;
    if (fx.hasXgOrGoals) score += 12;
    if (fx.hasH2h) score += 6;
    if (fx.hasInjuries) score += 6;
    if (fx.hasOdds) score += 6;
    score = Math.min(score, 96);

    const parsedKickoffMs = fx.kickoffIso ? Date.parse(fx.kickoffIso) : Number.NaN;
    const hasValidKickoff = Boolean(fx.kickoffIso) && !Number.isNaN(parsedKickoffMs);
    const isFinished = isFinishedOrVoidStatus(fx.statusShort);
    const mappedStatus = mapProviderStatus(fx.statusShort);
    const isInPlay = mappedStatus === "IN_PLAY";
    const evaluatedHorizon = hasValidKickoff ? evaluateHorizonEat(fx.kickoffIso, nowMs) : null;
    const isStalePast = hasValidKickoff && !isInPlay && parsedKickoffMs < nowMs;
    const isBeyondWindow = hasValidKickoff && !isInPlay && !isStalePast && evaluatedHorizon === null;

    const missingCount = [fx.hasForm, fx.hasXgOrGoals, fx.hasH2h, fx.hasInjuries, fx.hasOdds].filter((v) => !v).length;
    const dateOrStatusBlocked = isFinished || !hasValidKickoff || isStalePast || isBeyondWindow;
    const passed = !dateOrStatusBlocked && missingCount <= 3 && score >= 54;
    const market = !passed
      ? "SKIP / DATA NEEDED"
      : isPopular && score >= 76
        ? "1X2 (Home Win)"
        : fx.hasXgOrGoals && score >= 68
          ? "Over 1.5 Goals"
          : "1X (Double Chance)";

    const horizonId: SlipHorizonId = evaluatedHorizon ?? "24h";
    const apiSource = fx.reconciled ? "Both (Reconciled)" : fx.provider;
    const skipReason = isFinished
      ? `SKIP / DATA NEEDED — fixture is finished/void (${fx.statusShort.toUpperCase()}); excluded from pending pools.`
      : !hasValidKickoff
        ? "SKIP / DATA NEEDED — missing or invalid kickoff timestamp (EAT)."
        : isStalePast
          ? "SKIP / DATA NEEDED — stale/past fixture excluded from pending pools (EAT)."
          : isBeyondWindow
            ? "SKIP / DATA NEEDED — kickoff is outside the 7-day EAT slip window."
            : "SKIP / DATA NEEDED — missing form, H2H, injury, or odds verification.";

    return {
      match: fx.match.slice(0, 160),
      league: (fx.league || "MISSING_API_FIELD").slice(0, 120),
      horizonId,
      market: sanitizeMarket(market),
      estOdds: fx.hasOdds ? "[VERIFY LIVE]" : "[EST]",
      estProbability: passed ? `${Math.min(Math.max(score - 4, 55), 92)}%` : "N/A",
      apiSource,
      rationale: passed
        ? `Scored ${score}/100 via ${apiSource} (${isPopular ? "popular league" : "hidden-gem watch"}).`
        : skipReason,
      status: passed ? "VERIFIED" : "SKIP / DATA NEEDED",
      matchStatus: mappedStatus,
      inConfidenceBand: passed && fx.reconciled && score >= 88,
      kickoffWindow: hasValidKickoff ? formatKickoffEat(fx.kickoffIso).slice(0, 80) : "MISSING_API_FIELD",
      finalScore: "",
      postMortemNote: "",
      compositeScore: passed ? score : Math.min(score, 42),
      passed,
    };
  });

  const sorted = scored.sort((a, b) => Number(b.passed) - Number(a.passed) || b.compositeScore - a.compositeScore);
  const passedCount = sorted.filter((c) => c.passed).length;
  const skippedCount = 100 - passedCount;

  return {
    matchesProcessed: sorted.length,
    passedCount,
    skippedCount,
    candidates: sorted,
  };
}
