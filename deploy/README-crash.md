# Crash report upload (optional)

The app saves crash reports on the phone and offers them through the share sheet. Uploading is switched off (`CrashReporter.UPLOAD_ENABLED = false`) because the backend has no endpoint for it.

Proposed endpoint: `POST /api/crash` (no login needed, rate limited by IP, body max 20 KB), JSON `{ "report": "<text>" }`. Store in D1 table `crash_reports(id, created_at, install_id, app_version, report)` and show them in the admin panel. The text is already scrubbed of tokens and long secrets in the app; the server should still never log request headers for this route.
