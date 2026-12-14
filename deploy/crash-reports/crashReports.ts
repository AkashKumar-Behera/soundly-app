import { Hono } from 'hono'

// Adjust Env / auth middleware imports to match your Soundly Worker (api/src/index.ts).
type Bindings = { DB: D1Database }
type Variables = { user?: { id: string; role: string } }

export const crashReportsRoutes = new Hono<{ Bindings: Bindings; Variables: Variables }>()

const MAX_BODY_BYTES = 32 * 1024

/** POST /api/crash-reports — receives scrubbed crash reports from the Android app. */
crashReportsRoutes.post('/api/crash-reports', async (c) => {
  const user = c.get('user')
  if (!user) return c.json({ error: 'unauthorized' }, 401)

  const raw = await c.req.text()
  if (raw.length > MAX_BODY_BYTES) return c.json({ error: 'payload_too_large' }, 413)

  let body: Record<string, unknown>
  try {
    body = JSON.parse(raw)
  } catch {
    return c.json({ error: 'invalid_json' }, 400)
  }

  const stackTrace = String(body.stackTrace ?? '').slice(0, 24000)
  if (!stackTrace.trim()) return c.json({ error: 'missing_stack_trace' }, 400)

  const id = crypto.randomUUID()
  await c.env.DB.prepare(
    `INSERT INTO crash_reports
      (id, user_id, install_id, app_version, version_code, android_version, android_api, device_model, screen, thread, occurred_at, stack_trace)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
  )
    .bind(
      id,
      user.id,
      String(body.installId ?? 'unknown').slice(0, 64),
      String(body.appVersion ?? '').slice(0, 32),
      Number(body.versionCode ?? 0) || 0,
      String(body.androidVersion ?? '').slice(0, 32),
      Number(body.androidApi ?? 0) || 0,
      String(body.deviceModel ?? '').slice(0, 80),
      String(body.screen ?? '').slice(0, 80),
      String(body.thread ?? '').slice(0, 80),
      String(body.occurredAt ?? new Date().toISOString()).slice(0, 40),
      stackTrace,
    )
    .run()

  return c.json({ ok: true, id }, 201)
})

/** GET /api/admin/crash-reports — admin-only list of recent crash reports. */
crashReportsRoutes.get('/api/admin/crash-reports', async (c) => {
  const user = c.get('user')
  if (!user || user.role !== 'admin') return c.json({ error: 'forbidden' }, 403)

  const limit = Math.min(Math.max(Number(c.req.query('limit') ?? 50) || 50, 1), 200)
  const { results } = await c.env.DB.prepare(
    `SELECT id, user_id AS userId, install_id AS installId, app_version AS appVersion, version_code AS versionCode,
            android_version AS androidVersion, android_api AS androidApi, device_model AS deviceModel,
            screen, thread, occurred_at AS occurredAt, stack_trace AS stackTrace, created_at AS createdAt
     FROM crash_reports
     ORDER BY created_at DESC
     LIMIT ?`,
  )
    .bind(limit)
    .all()

  return c.json({ reports: results ?? [] })
})

/** DELETE /api/admin/crash-reports/:id — admin-only delete after a crash is fixed. */
crashReportsRoutes.delete('/api/admin/crash-reports/:id', async (c) => {
  const user = c.get('user')
  if (!user || user.role !== 'admin') return c.json({ error: 'forbidden' }, 403)

  await c.env.DB.prepare('DELETE FROM crash_reports WHERE id = ?').bind(c.req.param('id')).run()
  return c.json({ ok: true })
})
