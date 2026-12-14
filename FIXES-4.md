# Round 4 additions from the owner (do after FIXES-2.md and FIXES-3.md)

Priority: first the owner's reported bugs and core (admin crash J14, navigation J26, scroll perf J16, playback engine J20), then K1 and K2, then the K3+ features. If a feature needs a web backend change, build the app side behind a flag and write the server spec in deploy/ (never edit the web repo, never deploy).

K1. Full player collapse (bug). Swiping the full player down makes it translucent and it fades out and disappears. It must stay SOLID (opaque background the whole time) and morph smoothly into the mini player: shared size/position transform of the cover, title, artist and controls following the finger, then settle into the mini player. No fade to transparent. Release past a threshold collapses, otherwise it springs back.

K2. Multi-device playback (Spotify Connect style). The owner already has this in the web Soundly. Read how the web does it (read only): look in src/store, src/components (devices / connect / remote / sync), api/src/routes (me, rooms, watch, any devices or sessions route) for the device list, how a device is chosen as the player, and how commands and state travel (socket, durable object, polling). Implement the SAME protocol in the app: the app appears as a device for the same account, shows other devices (web tabs, other phones), can take over playback or control playback on another device (play/pause/seek/next/volume, queue), and shows "Playing on <device>" in the mini and full player. Do not invent a different model. If the server needs a change, spec it in deploy/README-devices.md.

K3. Sleep timer: 5/10/15/30/45/60 min, end of song, custom; fade out in the last 10 s; shown in the full player menu and notification.

K4. Equalizer: Android audio effect session on the ExoPlayer audio session: presets plus 5+ band sliders, bass boost, loudness; per-device saved; Settings > Playback and full player menu.

K5. Crossfade (0-12 s slider) and gapless playback (on by default), in Settings > Playback.

K6. Home screen widget (Glance): cover, title, artist, prev/play/next, opens the app; small and medium sizes; uses the dynamic or theme colour.

K7. Android Auto: confirm the J11 MediaLibraryService browse tree works (Recent, Liked, Playlists, Downloads, search) with automotive_app_desc; test with the Desktop Head Unit if available, otherwise say it is untested.

K8. Automatic crash reporting: an uncaught exception handler that saves a report (stack trace, app version, Android version, device model, screen, time; no tokens, no personal data, no song or user identifiers beyond an anonymous install id) to app storage, then on next launch shows "Soundly crashed last time, send report?" and offers Share (text) and, behind a flag, upload to a backend endpoint spec'd in deploy/README-crash.md. Settings > About > Crash reports lists them with share and clear.

K9. Queue / Up Next: drag to reorder, swipe to remove, clear, "Playing next" vs "From <source>" sections, add next / add to queue everywhere.

K10. Shuffle and repeat (off / all / one) consistent in full player, mini player menu, notification and Auto, and saved across restarts.

K11. Search: recent searches (save, remove, clear), live suggestions while typing from library and YouTube, voice search with the system speech recognizer.

K12. Quality and data saver: streaming quality (auto / normal / high where the source has it), Wi-Fi-only streaming option and Wi-Fi-only downloads, data saver that lowers quality on mobile data.

K13. Share any song: song menu > Share gives https://soundly.zemx.in/<web song route>/<id> (match the web's route, read only) and the app opens it via the same intent filter and soundly:// scheme as Jam links (J4); add the path to deploy/assetlinks notes.

K14. Synced (karaoke-style) lyrics: confirm line-by-line highlight following playback, tap a line to seek, auto-scroll; part of the parity list.

Finish with a K1-K14 status table next to the J table, and say plainly what is built but untested on a device.

K15. Mood and time mixes on Home: "Morning", "Workout", "Late night", "Focus" etc. built from listening history, time of day and song metadata (tempo/genre if the API has it), refreshed daily; carousel cards (J21 style).

K16. Full player visualizer: no per-song video exists, so add an optional animated background behind the cover: audio-reactive visualizer (Visualizer API on the player audio session; needs RECORD_AUDIO permission, ask only when the user turns it on) or a permission-free slow animated gradient/blur of the cover colours. Setting: Off / Animated cover / Visualizer. Keep it light on battery and off in data saver.

K17. Friend activity: the backend has no friends/following yet. Build the app side behind a flag (follow users, "Friends listening now" panel on Home/Profile) and write the server spec (follows table, privacy toggle, presence/now-playing endpoint or socket) in deploy/README-friends.md. Include a privacy switch "Share my listening activity" default off.

K18. Wake-up alarm with a favourite song: Settings > Alarm (time, days, song or playlist, volume ramp, snooze). Use AlarmManager setAlarmClock (exact, shows in status bar), ask for SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM as required, full-screen intent to stop/snooze, fall back to a bundled tone if the song can't load (offline). Survive reboot (BOOT_COMPLETED). Note Doze/MIUI battery caveats in README.

L1. Landscape (urgent, small): rotating the phone breaks the whole app. For now lock the app to portrait (activity screenOrientation, also the player and every activity) so nothing breaks. A landscape design is being reviewed separately; do not build a landscape layout unless told.
