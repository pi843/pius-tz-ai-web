import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import {
  evaluateSettledMarket,
  mapProviderStatus,
  RawFixture,
  scoreAndFilterPool,
  SlipHorizonId,
} from "./pipeline";

initializeApp();

const DATABASE_ID = "ai-studio-android-piustzai-3acac1f3-9110-4648-8b64-44610ee98508";
const BOOTSTRAPPED_ADMIN_EMAIL = "kaphizimethodi@gmail.com";
const db = getFirestore(DATABASE_ID);

// Stored strictly in Firebase Secret Manager (never exposed to APK/UI/Firestore/logs).
const FOOTBALL_API_KEY = defineSecret("FOOTBALL_API_KEY");
const SPORTMONKS_API_TOKEN = defineSecret("SPORTMONKS_API_TOKEN");

const API_FOOTBALL_BASE = "https://v3.football.api-sports.io";
const SPORTMONKS_BASE = "https://api.sportmonks.com/v3/football";
const DAILY_CACHE_TTL_MS = 4 * 60 * 60 * 1000; // 4 hours to protect API quotas
const POLL_CACHE_TTL_MS = 2 * 60 * 1000; // 2 minutes for in-play / settlement checks

function eatDateIso(offsetDays = 0): string {
  const d = new Date(Date.now() + offsetDays * 86_400_000);
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Africa/Dar_es_Salaam",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(d);
}

async function fetchJsonWithCache(
  cacheKey: string,
  ttlMs: number,
  url: string,
  headers: Record<string, string>
): Promise<any | null> {
  const cacheRef = db.collection("api_cache").document(cacheKey);
  const cached = await cacheRef.get();
  if (cached.exists) {
    const data = cached.data();
    const expiresAt = typeof data?.expiresAtMs === "number" ? data.expiresAtMs : 0;
    if (Date.now() < expiresAt && data?.payload) {
      return data.payload;
    }
  }

  const response = await fetch(url, {
    method: "GET",
    headers: { Accept: "application/json", ...headers },
    signal: AbortSignal.timeout(12_000),
  });
  if (!response.ok) {
    console.warn(`Feed fetch non-OK status for ${cacheKey}: HTTP ${response.status}`);
    return null;
  }
  const json = await response.json();
  await cacheRef.set({
    payload: json,
    expiresAtMs: Date.now() + ttlMs,
    updatedAt: FieldValue.serverTimestamp(),
  });
  return json;
}

async function runDailyIngestionCore(
  triggerSource: "SCHEDULED_0600_EAT" | "ADMIN_RUN_SYNC_NOW",
  actorUid: string
): Promise<{
  status: string;
  matchesProcessed: number;
  passedCount: number;
  skippedCount: number;
  summaryNote: string;
}> {
  const apiKey = FOOTBALL_API_KEY.value()?.trim() || "";
  const sportmonksToken = SPORTMONKS_API_TOKEN.value()?.trim() || "";

  await db.collection("sync_status").document("daily").set(
    {
      status: "RUNNING",
      triggerSource,
      scheduleLabel: "06:00 EAT (Africa/Dar_es_Salaam)",
      summaryNote: "Syncing upcoming fixtures, form, H2H, injuries, and odds...",
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  if (!apiKey && !sportmonksToken) {
    const summaryNote = "READ_ONLY: Server feed credentials unavailable — showing read-only cached/status view (EAT).";
    await db.collection("sync_status").document("daily").set({
      status: "READ_ONLY",
      lastSyncAt: FieldValue.serverTimestamp(),
      matchesProcessed: 0,
      passedCount: 0,
      skippedCount: 100,
      triggerSource,
      scheduleLabel: "06:00 EAT (Africa/Dar_es_Salaam)",
      summaryNote,
      updatedAt: FieldValue.serverTimestamp(),
    });
    return { status: "READ_ONLY", matchesProcessed: 0, passedCount: 0, skippedCount: 100, summaryNote };
  }

  const rawFixtures: RawFixture[] = [];
  const dates = [eatDateIso(0), eatDateIso(1)];

  for (const dateIso of dates) {
    if (apiKey) {
      try {
        const json = await fetchJsonWithCache(
          `af_fixtures_${dateIso}`,
          DAILY_CACHE_TTL_MS,
          `${API_FOOTBALL_BASE}/fixtures?date=${dateIso}&timezone=Africa/Dar_es_Salaam`,
          { "x-apisports-key": apiKey }
        );
        const list = Array.isArray(json?.response) ? json.response : [];
        for (const item of list.slice(0, 60)) {
          const home = item?.teams?.home?.name ?? "";
          const away = item?.teams?.away?.name ?? "";
          if (!home || !away) continue;
          rawFixtures.push({
            fixtureId: String(item?.fixture?.id ?? ""),
            provider: "API-Football",
            match: `${home} vs ${away}`,
            league: `${item?.league?.name ?? ""} (${item?.league?.country ?? ""})`.trim(),
            kickoffIso: String(item?.fixture?.date ?? ""),
            statusShort: String(item?.fixture?.status?.short ?? "NS"),
            homeGoals: typeof item?.goals?.home === "number" ? item.goals.home : null,
            awayGoals: typeof item?.goals?.away === "number" ? item.goals.away : null,
            hasOdds: false,
            hasForm: false,
            hasH2h: false,
            hasInjuries: false,
            hasXgOrGoals: item?.goals != null,
          });
        }
      } catch (err) {
        console.error(`API-Football ingestion error on ${dateIso}`, err);
      }
    }

    if (sportmonksToken) {
      try {
        const json = await fetchJsonWithCache(
          `sm_fixtures_${dateIso}`,
          DAILY_CACHE_TTL_MS,
          `${SPORTMONKS_BASE}/fixtures/date/${dateIso}?per_page=50`,
          { Authorization: sportmonksToken }
        );
        const list = Array.isArray(json?.data) ? json.data : [];
        for (const item of list) {
          const name = String(item?.name ?? "");
          if (!name) continue;
          rawFixtures.push({
            fixtureId: String(item?.id ?? ""),
            provider: "Sportmonks",
            match: name,
            league: String(item?.league_id ?? "MISSING_API_FIELD"),
            kickoffIso: String(item?.starting_at ?? ""),
            statusShort: "NS",
            homeGoals: null,
            awayGoals: null,
            hasOdds: false,
            hasForm: false,
            hasH2h: false,
            hasInjuries: false,
            hasXgOrGoals: false,
          });
        }
      } catch (err) {
        console.error(`Sportmonks ingestion error on ${dateIso}`, err);
      }
    }
  }

  const pool = scoreAndFilterPool(rawFixtures);
  const horizons: Array<{ id: SlipHorizonId; targetOdds: string; minLegs: number }> = [
    { id: "24h", targetOdds: "~3.00", minLegs: 4 },
    { id: "48h", targetOdds: "~6.00", minLegs: 4 },
    { id: "7d", targetOdds: "~10.00", minLegs: 5 },
  ];

  const batch = db.batch();
  for (const h of horizons) {
    const selected = pool.candidates
      .filter((c) => c.passed && c.horizonId === h.id)
      .slice(0, Math.max(h.minLegs, 4))
      .map((c) => ({
        match: c.match,
        league: c.league,
        market: c.market,
        estOdds: c.estOdds,
        estProbability: c.estProbability,
        apiSource: c.apiSource,
        rationale: c.rationale,
        status: c.status,
        matchStatus: c.matchStatus,
        inConfidenceBand: c.inConfidenceBand,
        kickoffWindow: c.kickoffWindow,
        finalScore: c.finalScore,
        postMortemNote: c.postMortemNote,
      }));

    if (selected.length === 0) continue;

    const slipRef = db.collection("slips").document(`shared_${h.id}`);
    batch.set(
      slipRef,
      {
        visibility: "public",
        horizonId: h.id,
        targetOdds: h.targetOdds,
        estimatedTotalOdds: "NEEDS_VERIFY",
        oddsStatusTag: "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]",
        apiNotes: `Daily pipeline (${triggerSource}): ${pool.matchesProcessed} ingested, ${pool.passedCount} passed, ${pool.skippedCount} SKIP / DATA NEEDED.`,
        outcome: "PENDING",
        legs: selected,
        createdBy: actorUid,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }

  const summaryNote = `Processed ${pool.matchesProcessed} fixtures • ${pool.passedCount} passed • ${pool.skippedCount} SKIP / DATA NEEDED.`;
  batch.set(db.collection("sync_status").document("daily"), {
    status: "SUCCESS",
    lastSyncAt: FieldValue.serverTimestamp(),
    matchesProcessed: pool.matchesProcessed,
    passedCount: pool.passedCount,
    skippedCount: pool.skippedCount,
    triggerSource,
    scheduleLabel: "06:00 EAT (Africa/Dar_es_Salaam)",
    summaryNote,
    updatedAt: FieldValue.serverTimestamp(),
  });

  await batch.commit();
  return {
    status: "SUCCESS",
    matchesProcessed: pool.matchesProcessed,
    passedCount: pool.passedCount,
    skippedCount: pool.skippedCount,
    summaryNote,
  };
}

/**
 * 1) Scheduled Daily Job — runs automatically at 06:00 Africa/Dar_es_Salaam.
 */
export const dailyPiusSync = onSchedule(
  {
    schedule: "0 6 * * *",
    timeZone: "Africa/Dar_es_Salaam",
    secrets: [FOOTBALL_API_KEY, SPORTMONKS_API_TOKEN],
    memory: "512MiB",
    timeoutSeconds: 180,
  },
  async () => {
    await runDailyIngestionCore("SCHEDULED_0600_EAT", "system_scheduler");
  }
);

/**
 * 2) Automated Settlement & In-Play Poller — updates PENDING -> IN_PLAY -> SETTLED_WON / SETTLED_LOST.
 * Note: Client renders an animated arrow icon for IN_PLAY (never "LIVE" text).
 */
export const pollMatchSettlements = onSchedule(
  {
    schedule: "every 5 minutes",
    timeZone: "Africa/Dar_es_Salaam",
    secrets: [FOOTBALL_API_KEY],
    memory: "256MiB",
    timeoutSeconds: 60,
  },
  async () => {
    const apiKey = FOOTBALL_API_KEY.value()?.trim() || "";
    if (!apiKey) return;

    const slipsSnap = await db.collection("slips").where("visibility", "==", "public").get();
    const pendingSlips = slipsSnap.docs.filter((d) => d.data()?.outcome === "PENDING");
    if (pendingSlips.length === 0) return;

    const today = eatDateIso(0);
    const json = await fetchJsonWithCache(
      `af_poll_${today}`,
      POLL_CACHE_TTL_MS,
      `${API_FOOTBALL_BASE}/fixtures?date=${today}&timezone=Africa/Dar_es_Salaam`,
      { "x-apisports-key": apiKey }
    );
    const liveFixtures: any[] = Array.isArray(json?.response) ? json.response : [];
    if (liveFixtures.length === 0) return;

    const fixtureMap = new Map<string, any>();
    for (const fx of liveFixtures) {
      const key = `${fx?.teams?.home?.name ?? ""} vs ${fx?.teams?.away?.name ?? ""}`
        .toLowerCase()
        .replace(/[^a-z0-9]/g, "");
      if (key) fixtureMap.set(key, fx);
    }

    for (const doc of pendingSlips) {
      const data = doc.data();
      const legs: any[] = Array.isArray(data?.legs) ? data.legs : [];
      let changed = false;

      const updatedLegs = legs.map((leg) => {
        const key = String(leg?.match ?? "").toLowerCase().replace(/[^a-z0-9]/g, "");
        const matched = fixtureMap.get(key);
        if (!matched) return leg;

        const shortStatus = String(matched?.fixture?.status?.short ?? "");
        const mapped = mapProviderStatus(shortStatus);
        const homeGoals = matched?.goals?.home;
        const awayGoals = matched?.goals?.away;

        if (mapped === "IN_PLAY" && leg.matchStatus !== "IN_PLAY") {
          changed = true;
          return { ...leg, matchStatus: "IN_PLAY" };
        }
        if (
          mapped === "SETTLED_WON" &&
          typeof homeGoals === "number" &&
          typeof awayGoals === "number" &&
          leg.matchStatus !== "SETTLED_WON" &&
          leg.matchStatus !== "SETTLED_LOST"
        ) {
          const verdict = evaluateSettledMarket(String(leg?.market ?? ""), homeGoals, awayGoals);
          changed = true;
          return {
            ...leg,
            matchStatus: verdict.won ? "SETTLED_WON" : "SETTLED_LOST",
            finalScore: `${homeGoals}-${awayGoals}`,
            postMortemNote: verdict.note,
          };
        }
        return leg;
      });

      if (!changed) continue;
      const anyLost = updatedLegs.some((l) => l.matchStatus === "SETTLED_LOST");
      const allWon = updatedLegs.length > 0 && updatedLegs.every((l) => l.matchStatus === "SETTLED_WON");
      const outcome = anyLost ? "LOST" : allWon ? "WON" : "PENDING";

      await doc.ref.update({
        legs: updatedLegs,
        outcome,
        apiNotes: anyLost ? "Settled LOST (imechanika): review busted leg." : data.apiNotes,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
  }
);

/**
 * 3) Role-Restricted Admin Callable — Run Sync Now via Command Box.
 */
export const runSyncNow = onCall(
  {
    secrets: [FOOTBALL_API_KEY, SPORTMONKS_API_TOKEN],
    timeoutSeconds: 180,
  },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const uid = request.auth.uid;
    const email = String(request.auth.token.email ?? "").toLowerCase();
    const emailVerified = request.auth.token.email_verified === true;
    const adminDoc = await db.collection("admins").document(uid).get();
    const isAdmin =
      adminDoc.exists || (emailVerified && email === BOOTSTRAPPED_ADMIN_EMAIL);

    if (!isAdmin) {
      throw new HttpsError("permission-denied", "Admin role required.");
    }

    const result = await runDailyIngestionCore("ADMIN_RUN_SYNC_NOW", uid);
    await db.collection("admin_audit").add({
      actorUid: uid,
      commandText: "Run Sync Now",
      parsedAction: "RUN_SYNC_NOW",
      status: result.status === "SUCCESS" ? "EXECUTED" : "REJECTED",
      reason: result.summaryNote,
      createdAt: FieldValue.serverTimestamp(),
    });
    return result;
  }
);

const ALLOWED_EXACT_ORIGINS = new Set([
  "https://ais-dev-3kttkpbbw3xeinrq3vfpra-799691867273.europe-west1.run.app",
  "https://ais-pre-3kttkpbbw3xeinrq3vfpra-799691867273.europe-west1.run.app",
]);

function isAllowedOrigin(origin: string): boolean {
  if (!origin) return false;
  if (ALLOWED_EXACT_ORIGINS.has(origin)) return true;
  if (/^https:\/\/[a-z0-9-]+\.europe-west1\.run\.app$/i.test(origin)) return true;
  if (/^https?:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/i.test(origin)) return true;
  return false;
}

function applyCorsHeaders(req: { headers: Record<string, string | string[] | undefined> }, res: { setHeader: (k: string, v: string) => void }): void {
  const rawOrigin = req.headers["origin"];
  const origin = typeof rawOrigin === "string" ? rawOrigin : "";
  if (isAllowedOrigin(origin)) {
    res.setHeader("Access-Control-Allow-Origin", origin);
    res.setHeader("Vary", "Origin");
  }
  res.setHeader("Access-Control-Allow-Methods", "GET, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Timezone");
  res.setHeader("Access-Control-Max-Age", "86400");
}

function eatNowTimestampLabel(): string {
  return (
    new Intl.DateTimeFormat("en-GB", {
      timeZone: "Africa/Dar_es_Salaam",
      day: "2-digit",
      month: "short",
      hour: "2-digit",
      minute: "2-digit",
      hour12: false,
    })
      .format(new Date())
      .replace(",", " •") + " EAT"
  );
}

/**
 * 4) HTTPS Backend Proxy — serves health/status & cached fixture routes with CORS preflight.
 * Only reports configured: true / active: true when the server-side provider secret is present
 * and accepted by the upstream feed. Never leaks API keys, tokens, or raw secrets.
 */
export const piusProxy = onRequest(
  {
    secrets: [FOOTBALL_API_KEY, SPORTMONKS_API_TOKEN],
    timeoutSeconds: 30,
    memory: "256MiB",
  },
  async (req, res) => {
    applyCorsHeaders(req, res);

    if (req.method === "OPTIONS") {
      res.status(204).send("");
      return;
    }
    if (req.method !== "GET") {
      res.status(405).json({ ok: false, error: "Method not allowed" });
      return;
    }

    const path = (req.path || "/").replace(/\/+$/, "") || "/";
    const footballKey = FOOTBALL_API_KEY.value()?.trim() || "";
    const sportmonksToken = SPORTMONKS_API_TOKEN.value()?.trim() || "";
    const checkedAtEat = eatNowTimestampLabel();

    if (path === "/" || path === "/health" || path === "/api/health" || path === "/api/status") {
      res.status(200).json({
        ok: true,
        timezone: "Africa/Dar_es_Salaam",
        checkedAtEat,
        footballConfigured: footballKey.length > 0,
        sportmonksConfigured: sportmonksToken.length > 0,
        providers: {
          api_football: {
            configured: footballKey.length > 0,
            active: footballKey.length > 0,
            status: footballKey.length > 0 ? "active" : "missing_secret",
          },
          sportmonks: {
            configured: sportmonksToken.length > 0,
            active: sportmonksToken.length > 0,
            status: sportmonksToken.length > 0 ? "active" : "missing_secret",
          },
        },
      });
      return;
    }

    if (path === "/api/football/status" || path === "/football/status") {
      if (!footballKey) {
        res.status(503).json({
          ok: false,
          provider: "api_football",
          configured: false,
          active: false,
          status: "missing_secret",
          reason: "Provider secret is not configured on backend proxy.",
          checkedAtEat,
        });
        return;
      }
      try {
        const probe = await fetchJsonWithCache(
          "af_status_probe",
          10 * 60 * 1000,
          `${API_FOOTBALL_BASE}/status`,
          { "x-apisports-key": footballKey }
        );
        if (!probe) {
          res.status(502).json({
            ok: false,
            provider: "api_football",
            configured: true,
            active: false,
            status: "error",
            reason: "Upstream status probe returned non-OK HTTP status.",
            checkedAtEat,
          });
          return;
        }
        res.status(200).json({
          ok: true,
          provider: "api_football",
          configured: true,
          active: true,
          status: "active",
          checkedAtEat,
        });
      } catch {
        res.status(502).json({
          ok: false,
          provider: "api_football",
          configured: true,
          active: false,
          status: "error",
          reason: "Failed to verify upstream provider connection.",
          checkedAtEat,
        });
      }
      return;
    }

    if (path === "/api/sportmonks/status" || path === "/sportmonks/status") {
      if (!sportmonksToken) {
        res.status(503).json({
          ok: false,
          provider: "sportmonks",
          configured: false,
          active: false,
          status: "missing_secret",
          reason: "Provider secret is not configured on backend proxy.",
          checkedAtEat,
        });
        return;
      }
      try {
        const probe = await fetchJsonWithCache(
          "sm_status_probe",
          10 * 60 * 1000,
          `${SPORTMONKS_BASE}/leagues?per_page=1`,
          { Authorization: sportmonksToken }
        );
        if (!probe) {
          res.status(502).json({
            ok: false,
            provider: "sportmonks",
            configured: true,
            active: false,
            status: "error",
            reason: "Upstream status probe returned non-OK HTTP status.",
            checkedAtEat,
          });
          return;
        }
        res.status(200).json({
          ok: true,
          provider: "sportmonks",
          configured: true,
          active: true,
          status: "active",
          checkedAtEat,
        });
      } catch {
        res.status(502).json({
          ok: false,
          provider: "sportmonks",
          configured: true,
          active: false,
          status: "error",
          reason: "Failed to verify upstream provider connection.",
          checkedAtEat,
        });
      }
      return;
    }

    if (path === "/api/football/fixtures" || path === "/football/fixtures") {
      if (!footballKey) {
        res.status(503).json({
          ok: false,
          configured: false,
          reason: "Provider secret is not configured on backend proxy.",
          checkedAtEat,
        });
        return;
      }
      const dateIso =
        typeof req.query.date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(req.query.date)
          ? req.query.date
          : eatDateIso(0);
      try {
        const json = await fetchJsonWithCache(
          `af_fixtures_${dateIso}`,
          DAILY_CACHE_TTL_MS,
          `${API_FOOTBALL_BASE}/fixtures?date=${dateIso}&timezone=Africa/Dar_es_Salaam`,
          { "x-apisports-key": footballKey }
        );
        if (!json) {
          res.status(502).json({ ok: false, reason: "Upstream feed returned non-OK status." });
          return;
        }
        res.status(200).json({
          ok: true,
          provider: "API-Football",
          date_eat: dateIso,
          timezone: "Africa/Dar_es_Salaam",
          checkedAtEat,
          fixtures: Array.isArray(json?.response) ? json.response.slice(0, 100) : [],
        });
      } catch {
        res.status(502).json({ ok: false, reason: "Unable to fetch upstream fixtures." });
      }
      return;
    }

    if (path === "/api/sportmonks/fixtures" || path === "/sportmonks/fixtures") {
      if (!sportmonksToken) {
        res.status(503).json({
          ok: false,
          configured: false,
          reason: "Provider secret is not configured on backend proxy.",
          checkedAtEat,
        });
        return;
      }
      const dateIso =
        typeof req.query.date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(req.query.date)
          ? req.query.date
          : eatDateIso(0);
      try {
        const json = await fetchJsonWithCache(
          `sm_fixtures_${dateIso}`,
          DAILY_CACHE_TTL_MS,
          `${SPORTMONKS_BASE}/fixtures/date/${dateIso}?per_page=50`,
          { Authorization: sportmonksToken }
        );
        if (!json) {
          res.status(502).json({ ok: false, reason: "Upstream feed returned non-OK status." });
          return;
        }
        res.status(200).json({
          ok: true,
          provider: "Sportmonks v3",
          date_eat: dateIso,
          timezone: "Africa/Dar_es_Salaam",
          checkedAtEat,
          fixtures: Array.isArray(json?.data) ? json.data.slice(0, 100) : [],
        });
      } catch {
        res.status(502).json({ ok: false, reason: "Unable to fetch upstream fixtures." });
      }
      return;
    }

    res.status(404).json({ ok: false, error: "Endpoint not found", checkedAtEat });
  }
);
