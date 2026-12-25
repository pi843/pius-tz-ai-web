# Backend Proxy & Timezone Setup Guide — Pius Tz AI

> **Gemini API (Firebase AI Logic) is already enabled and requires NO API key.** Do **not** add `GEMINI_API_KEY` to `.env` or Secrets.
>
> **Preview & Publish require NO manual local CLI steps and NO APK-embedded football API keys.** If the backend proxy or scheduled cloud cron jobs are not yet deployed, the app gracefully runs in a read-only cached/status view without crashing.

## 1. Single Configurable Backend Proxy URL

API-Football and Sportmonks credentials stay strictly on the server side. On the Android client, only a single optional HTTPS base URL is read from environment/config (`BACKEND_PROXY_URL` in `.env` / Secrets):

- Leave `BACKEND_PROXY_URL` unset or at its placeholder (`YOUR_BACKEND_PROXY_URL_HERE`) to run safely in read-only cached/status fallback mode.
- The URL and all credentials are **never** hardcoded in source code, logged, stored in Firestore, or displayed anywhere in the UI.

Expected authenticated HTTPS proxy routes:

- `GET /api/football/status`
- `GET /api/football/fixtures?date=YYYY-MM-DD` (evaluated in `Africa/Dar_es_Salaam` / EAT)
- `GET /api/sportmonks/status`
- `GET /api/sportmonks/fixtures?date=YYYY-MM-DD` (evaluated in `Africa/Dar_es_Salaam` / EAT)

## 2. Default Timezone: Dar es Salaam (EAT / UTC+3)

All match kickoff times, countdowns, daily sync timestamps (`lastSyncAt`), live status checks, settled slip histories, and 24 Hours / 2 Days / Weekly slip windows use **`Africa/Dar_es_Salaam` (EAT / UTC+3)** as the single default timezone.

## 3. Optional Scheduled Cloud Jobs (`functions/`)

When ready to activate automated server-side daily ingestion:

- `dailyPiusSync`: Runs daily at `06:00 Africa/Dar_es_Salaam`, caches responses in Firestore `api_cache/` (4-hour TTL), scores the 100-match funnel with strict market lock, publishes `shared_24h` / `shared_48h` / `shared_7d`, and writes metadata (`lastSyncAt`, `status`, `matchesProcessed`, `skippedCount`) to `/sync_status/daily`.
- `pollMatchSettlements`: Runs every 5 minutes (2-minute cache TTL) to move active legs `PENDING -> IN_PLAY -> SETTLED_WON / SETTLED_LOST` and record busted legs in the Results Archive.
- `runSyncNow`: Authenticated HTTPS callable strictly requiring `role === 'admin'`.
