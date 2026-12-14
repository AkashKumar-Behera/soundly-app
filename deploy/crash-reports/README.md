# Automatic Crash Reports (Server Side)

The Android app saves uncaught exceptions locally as scrubbed JSON and automatically `POST`s them to `https://soundly.zemx.in/api/crash-reports` on next launch using the same `Authorization: Bearer <token>` header. If offline or the route is not deployed yet, reports stay on disk and retry on the next launch; once `2xx` is returned, the local file is deleted.

## 1. Apply the D1 migration

```bash
wrangler d1 execute <YOUR_DB_NAME> --remote --file=001_crash_reports.sql
```

## 2. Mount the Worker routes

Copy `crashReports.ts` into `api/src/routes/crashReports.ts` and mount it in `api/src/index.ts` after your auth middleware:

```ts
import { crashReportsRoutes } from './routes/crashReports'

app.route('/', crashReportsRoutes)
```

## 3. Endpoints

- `POST /api/crash-reports` (authenticated) — stores a crash report (capped at 32 KB).
- `GET /api/admin/crash-reports?limit=50` (admin only) — lists recent crash reports newest-first.
- `DELETE /api/admin/crash-reports/:id` (admin only) — removes a resolved crash report.
