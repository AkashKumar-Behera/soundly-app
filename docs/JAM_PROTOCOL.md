# Soundly Jam Real-Time Sync Protocol

## 1. Architecture
- **Single Source of Truth**: Cloudflare Durable Object `Room` (`src/do/room.ts`).
- Clients **never** mutate room state locally; they only send intent messages (`play`, `toggle`, `seek`, `jump`, `next`, `enqueue`).
- The server applies the change, increments `v` (`version`), sets `serverStartTime` (ms, server clock), persists state, and broadcasts `{ type: "state", state, serverNow }` to all connected sockets.

## 2. State Schema
```json
{
  "type": "state",
  "serverNow": 1734300000000,
  "state": {
    "v": 12,
    "version": 12,
    "queue": [{ "id": "...", "title": "...", "artist": "...", "album": "...", "duration": 210, "hue": 140, "hue2": 180, "thumb": true }],
    "index": 0,
    "playing": true,
    "pos": 0.0,
    "at": 1734300001500,
    "serverStartTime": 1734300001500
  }
}
```
- `pos`: playback position in seconds at `serverStartTime`.
- `serverStartTime` (also mirrored in `at`): server epoch ms when playback at `pos` begins.
  - On `play`, `toggle` (to playing), `jump`, `next`, or first `enqueue`: `serverStartTime = now + 1500` ms.
  - On `seek` while playing: `serverStartTime = now + 350` ms.
  - When paused: `serverStartTime = now`.

## 3. Clock Synchronization
1. **Initial Burst**: On WebSocket open, send 6 `{ type: "ping", t: localNowMs }` messages spaced ~150 ms apart.
2. Server replies `{ type: "pong", t: clientT, serverNow: Date.now() }`.
3. For each pong:
   - `rtt = localNow - t`
   - `offset = serverNow - (t + rtt / 2)`
4. On initial burst, adopt the offset from the sample with the **lowest RTT**.
5. **Steady State**: Every 3 seconds, send a `ping`. Keep a sliding window of the last 20 samples; select the **fastest 5** (lowest RTT).
   - `clockOffsetMs` = median of those 5 offsets.
   - `clockSkew` (rate drift) = ordinary least-squares slope of `offset` vs `t` over the window (clamped to `[-0.002, +0.002]`).
6. Estimated server time: `serverNow = localNow + clockOffsetMs + clockSkew * (localNow - refLocalTime)`.

## 4. Scheduled Start
- When `playing == true` and `serverStartTime > serverNow`:
  - `delayMs = serverStartTime - serverNow - outputLatencyMs + userSyncAdjustMs`
  - **Android**: Seek ExoPlayer to `pos * 1000`, pause, and schedule `play()` via `Handler(Looper.getMainLooper()).postDelayed(delayMs)`.
  - **iOS**: Seek AVPlayer to `pos`, then call `player.setRate(1.0, time: CMTime(seconds: pos, preferredTimescale: 600), atHostTime: CMClockGetTime(CMClockGetHostTimeClock()) + CMTime(seconds: delayMs / 1000.0, preferredTimescale: 600))`.

## 5. Drift Correction (Every 1 second while playing)
- Expected position (ms):
  `expectedMs = pos * 1000 + (serverNow - serverStartTime) - outputLatencyMs + userSyncAdjustMs`
- `driftMs = actualMs - expectedMs`
- **Output latency**:
  - Android: ExoPlayer/AudioTrack latency estimate (or 0 ms if unavailable).
  - iOS: `(AVAudioSession.sharedInstance().outputLatency + AVAudioSession.sharedInstance().ioBufferDuration) * 1000`.
- **User Sync Adjust**: Per-device slider `-300 .. +300 ms` (for Bluetooth earbuds), persisted locally.
- **Correction rules**:
  - `|driftMs| <= 20 ms`: reset playback rate to `1.0x`.
  - `50 ms <= |driftMs| <= 800 ms`: smoothly adjust playback speed (`0.97x` if ahead, `1.03x` if behind) until `|driftMs| <= 20 ms`.
  - `|driftMs| > 800 ms`: hard seek to `expectedMs` and reset rate to `1.0x`.

## 6. Reconnect & Invites
- On WebSocket reconnect, server immediately sends the full `state` snapshot, `chat_history`, `room_meta`, and `members`.
- Invites:
  - `POST /api/rooms/:code/invite { userId }` pushes `{ type: "jam_invite", code, from: { id, name, avatarUrl } }` over the user's live socket.
  - `POST /api/rooms/:code/decline { inviterId }` pushes `{ type: "jam_invite_declined", code, from: { id, name } }` back to the inviter.
