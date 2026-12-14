# Server change needed: Jam chat

## What the room socket does today (read only: `api/src/do/room.ts`)
`webSocketMessage` handles `ping`, `play`, `toggle`, `seek`, `jump`, `next`, `enqueue`. Any other `type` hits `default: return` and is dropped, and nothing is relayed to the other members. So the existing socket cannot carry chat, and the web repo was not changed.

## Proposed change (ephemeral, no database)
In `webSocketMessage`, before `const s = { ...(await this.load()) }`, add:

```ts
if (msg.type === 'chat') {
  const m = ws.deserializeAttachment() as Member | null
  const text = String(msg.text ?? '').trim().slice(0, 300)
  const track = toTrack(msg.track)            // optional tagged song, same shape as enqueue
  if (!m || (!text && !track)) return
  // allow about 1 message per 700 ms per socket
  this.broadcast({ type: 'chat', id: crypto.randomUUID(), from: { id: m.id, name: m.name }, text, track: track ?? undefined, at: Date.now() })
  return
}
```
No history: messages live only in the clients while the room is open. If history is wanted later, add a D1 table `room_chat(room, id, user_id, text, track_json, at)` and a `GET /api/rooms/:code/chat` route that returns the last 50 for members.

Message shapes
- client to server: `{ "type": "chat", "text": "this one!", "track": { ...same as enqueue... } }`
- server to everyone: `{ "type": "chat", "id", "from": { "id", "name" }, "text", "track"?, "at" }`

Tapping a tagged song in the app sends the existing `enqueue` message, so no more server work is needed for "add to shared queue".

## App side
Built and switched off with `JamChat.ENABLED = false` in `app/src/main/java/com/zemx/soundly/ui/screens/JamChat.kt`. After the server change is deployed, set it to `true` and ship a new version (README-update.md). The web client ignores unknown message types, so web and app stay compatible.
