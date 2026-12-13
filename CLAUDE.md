# Soundly Android - rules for AI agents

- This folder is the native Android app for Soundly (Kotlin + Jetpack Compose). The web app lives in `C:\Development\Spotify clone` and a worktree in `C:\Development\soundly-missyou`: READ ONLY. Never write, commit or run npm/wrangler there.
- Git: commit locally after each finished piece of work. Never push. Never deploy anything. Never add Co-Authored-By or "Generated with" lines.
- Never put tokens, session cookies, link codes or passwords in git, logs or code. Secrets go in git-ignored `local.properties` or are entered at runtime.
- Do not install the APK on any device (adb install) unless the owner says so in this chat.
- Design reference: `design/stitch/stitch_soundly_premium_music_player/<screen>/code.html` (exact Tailwind source) and `screen.png` (412 dp wide render, 2x). The app must look like these, pixel for pixel as far as Compose allows.
- Brand assets: `design/brand/` (copied from the web app).
