# Round 1 fixes: owner tested the app on his POCO F5 (Android, HyperOS)

Follow CLAUDE.md. Fix EVERY point below, then reach feature parity with the web Soundly app (read-only source: `C:\Development\Spotify clone\src` pages/components/store and `api/src/routes`). Keep the Stitch dark look; new screens must use the same tokens and components so they look like part of the same design.

## A. Bugs and feel (fix all)
1. Media notification: album art does not show (the thumb URL needs the Bearer token, so load the cover bitmap yourself with the token / Coil and give it to the MediaSession as artworkData or a content provider URI). The NEXT button is missing from the notification: make sure prev / play-pause / next all show (player commands + session custom layout as needed).
2. App feels laggy. Profile the obvious causes (recompositions, heavy work on main thread, palette on main thread, unbounded lists not lazy, image sizes). It must feel smooth like Spotify / YT Music.
3. Bottom nav: tapping the label ("Home") does nothing, only the small icon works, often needs a double tap. Make the whole nav item (icon + label + padding, at least 64dp wide x full bar height) one big ripple tap target. Bigger icons where the design allows.
4. Home tab is broken: after opening Search you cannot get back to Home at all. Fix nav state (popUpTo start, saveState/restoreState, launchSingleTop) for all tabs, and tapping the current tab scrolls to top.
5. No animations anywhere, everything jumps. Add smooth Material motion: tab switch fade/slide, screen push/pop shared-axis, press scale on cards and buttons, animated list item placement, sheet open/close, mini player -> full player expand.
6. Full Now Playing: swipe DOWN must drag it down and minimize to the mini player (follows the finger, with velocity fling). Back still works.
7. Search: while the user is typing or has results, the "Browse genres" block must disappear and results must show directly at the top. Genres only on the empty search state. No need to close the keyboard and scroll to see results.
8. Song request: after requesting, the user sees nothing. Show a snackbar, and a Requests screen (reachable from Search, Library and Profile) listing my requests with live status/progress like the web Requests page.
9. Three-dot (more) buttons that do nothing: Library top bar and Jam top bar. Give them real menus (Library: sort, grid/list, create playlist, import YouTube playlist; Jam: copy code/link, share invite, members, leave/end room, settings). No dead buttons anywhere in the app: every button must do something real.
10. Library: switch to a GRID layout by default (2 big square cards per row) with a grid/list toggle that is remembered. Playlist covers must be the 2x2 mosaic of the playlist's first 4 song covers (like the web app builds it), on the Library grid and the playlist detail page.
11. Settings: Dark / Light / System buttons do nothing. Replace with the web app's THEMES: Dark, Dynamic (colours from the playing song across the WHOLE app, not just the player), Amoled (pure black), and the seasonal themes the web has (Halloween, Batman: decor SVGs exist in `public/halloween` and `public/batman`). Read `src/store/app.ts`, `src/pages/Settings.tsx`, `src/App.tsx`, `HalloweenDecor.tsx`, `BatmanDecor.tsx`. Dynamic colour must tint home, lists, nav, chips etc., not only Now Playing.
12. Settings screen hides the bottom nav. Keep the nav visible on Settings (and other top-level pushes) or at least keep the mini player.
13. Song three-dot sheet: sometimes the album art disappears. Fix. "Song info" shows only the artist and 0.0 seconds: show real title, artist, album, duration, plays, added date, file size/format if the API gives it.
14. "Audio quality" row is pointless (always original). Remove it, or make it real only if the API supports quality.
15. Downloads/Storage shows a fake "1.4 GB". Show real numbers only. Implement real offline downloads (save stream to app storage with the token, play from disk offline, delete, storage used) like the web "Save for offline" for allowed roles.
16. Account shows role "Admin", tapping Admin does nothing. Build a native Admin panel matching the web admin tabs (`src/pages/admin/*`): Overview/analytics, request Queue (approve/reject), Songs (edit/delete), Users (roles, limits, Pro, usage), Invites, Artists, Categories, Lyrics, Karaoke, Settings/limits, Activity log. Only visible to admins.
17. Notifications row only says "manage in Android settings". Build a real in-app Notifications page (toggles for request approved/ready, jam invites, new songs etc., plus a link to system settings).
18. About page shows "Empty / loading" placeholders and demo sections. Make a real About page (app version, build, server health from /api/health, links). Remove every leftover demo/placeholder state from real screens when signed in.

## B. Feature parity with web Soundly (smooth native versions)
Read each web page and bring it over: Home (all shelves), Artists list + Artist page, Category pages, Search, Library, Playlist, Requests, History, Wrapped (story-style recap, year / 30 days / all time), Settings (all real options), Storage, Room/Jam join + listen together, Lyrics (synced), KARAOKE (the web has karaoke: `api/src/routes/karaoke.ts`, stems, karaoke UI in src): add a karaoke mode on songs that have it. Do NOT bring Games (owner does not want games).

## C. Process
- Work through A first, then B. Commit locally after each finished group (no push, no deploy, never touch the web repo).
- `gradlew assembleDebug` must be green at the end. Run the ShotTest/SmokeTest too.
- Do NOT adb install; the owner installs after he says yes.
- At the end print a table: each point A1-A18 and each B feature -> done / partly / not done, with one line why.

## A19 (added later by the owner)
- Add a festive Christmas / New Year theme as one more option in the Settings theme list next to Dark, Dynamic, Amoled, Halloween, Batman. Dark graphite base, festive accent (deep red/gold/pine green), light decor like the Halloween/Batman themes do (snowflakes, small lights or stars), tasteful, not cartoonish. Keep it in the theme picker preview too.

