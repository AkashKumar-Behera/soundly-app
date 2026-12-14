-- D1 migration: store automatic Android crash reports
CREATE TABLE IF NOT EXISTS crash_reports (
  id TEXT PRIMARY KEY,
  user_id TEXT,
  install_id TEXT NOT NULL,
  app_version TEXT NOT NULL,
  version_code INTEGER NOT NULL DEFAULT 0,
  android_version TEXT NOT NULL DEFAULT '',
  android_api INTEGER NOT NULL DEFAULT 0,
  device_model TEXT NOT NULL DEFAULT '',
  screen TEXT NOT NULL DEFAULT '',
  thread TEXT NOT NULL DEFAULT '',
  occurred_at TEXT NOT NULL,
  stack_trace TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_crash_reports_created_at ON crash_reports(created_at DESC);
