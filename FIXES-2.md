# Fix list round 3: Jam (owner tested the round 2 build on his POCO F5)

Match the web Soundly Jam exactly. Read the web source (read only, never edit): src/components/ListenTogether.tsx, src/store/room.ts, src/pages/RoomJoin.tsx, src/App.tsx (route for joining), api/src/routes/rooms.ts, api/src/types.ts, api/src/index.ts.

J1. Web interop. The owner started a Jam in the app and could not join it from the web app (and the reverse). The app must create and join the SAME rooms the web uses: same create endpoint, same code, same WebSocket protocol and message shapes, same host/guest rules. A room made on the web must be joinable from the app by code or link, and a room made in the app must be joinable from the web. Verify against the server code, message by message.

J2. No fake people. The Invite sheet / Friends list shows demo people ("Maya in this jam", "connected", Rohan, Elina) who do not exist. Remove all demo participants and demo friends from Jam when signed in. Show only real participants from the room's server state (names/avatars the server sends), live, including when someone joins or leaves. If the web has no friends list, do not invent one: show the real participant list and the share/code options only. Empty state when you are alone.

J3. Code. The app shows a long fixed code like "SND-MSPRHA" that never changes. Use the real code the server returns when the room is created, in the same short format the web shows. A new Jam must give a new code. No hardcoded or demo code when signed in.

J4. Share link. Sharing currently gives a soundly.zemx.in link that opens the web. The link must open the app's Jam when the app is installed:
- Use the same join URL format the web uses (e.g. https://soundly.zemx.in/<web join route>/<CODE>) so web users can still open it.
- Add an Android intent filter for that https path (android:autoVerify="true") and a custom scheme fallback soundly://jam/<CODE>. Opening either one goes straight into joining that room in the app (sign-in first if needed, then join).
- Verified App Links need https://soundly.zemx.in/.well-known/assetlinks.json on the server. Do NOT touch the web repo or deploy. Instead write the exact assetlinks.json content (package com.zemx.soundly, the debug signing SHA-256 from this machine's debug keystore) to deploy/assetlinks.json in this repo, and note in README that it must be deployed for one-tap opening; until then Android shows "Open with Soundly" or the user enables Open supported links in app info.
- Also handle the join link when the app is already open (onNewIntent).

J5. No dead or fake parts left anywhere in Jam (three-dot menu, leave, end, host controls) when signed in.

Process: same rules as CLAUDE.md. assembleDebug green, shot/smoke tests pass, commit locally, never push, deploy or adb install. End with a J1-J5 status table and say plainly what you could not verify without a second device.

J6. Bottom nav tap feel. Tapping a bottom nav item shows a big white square/box highlight. Remove it. Use a subtle pill indicator plus a soft ripple clipped to the pill, tinted with the current theme accent (no white flash, no square). Check every theme.

J7. Tab transitions. Switching bottom nav tabs still jumps instantly. Make the whole page slide horizontally: going to a tab on the right slides the current page out to the left and the new one in from the right, and the reverse for tabs on the left (direction by tab index), smooth with a short fade, about 300 ms. Also allow a left/right swipe on the page content to move between adjacent tabs if it doesn't fight horizontal carousels. Confirm the old content doesn't flash first.


J8. Swipe between tabs. Left/right swipe on page content changes the bottom nav tab: Home -> Search -> Library -> Jam and back (swipe left goes to the next tab on the right). Works on empty areas and vertical lists; horizontal carousels/rows and the seek bar keep their own horizontal scroll (they win). Pager-like follow-the-finger feel with the J7 slide, not a sudden switch.

J9. Home greeting. "Good afternoon Akash" is crammed on one line. Make it two lines: small greeting ("Good afternoon") on top, the name ("Akash") larger right below, clean hierarchy, avatar aligned to the block.

J10. Wrapped. "Your Soundly Wrapped" currently shows as a daily thing. Make it a yearly Wrapped for the current year and hide its Home card / entry points until 25 Dec (show from 25 Dec to about 10 Jan, for that year). Keep the Wrapped screen code; the admin can still open it. Use the web /api/wrapped year parameter if it has one.

J11. Google / system integration without a Play developer account (skip App Actions and Play Store). Make sure the MediaSessionService + MediaStyle notification are complete so "Ok Google, pause / play / next / previous / resume" controls current playback, lock screen and notification shade show art, title, artist, prev/play/next and seek; headset and Bluetooth media buttons work; audio focus (pause on call or other app, duck on notifications) and becoming-noisy (pause when headphones unplug). Add Android Auto media browsing (MediaLibraryService browse tree: Recent, Liked, Playlists, search) with the automotive_app_desc meta-data. Add a quick settings tile or home screen app shortcuts (Liked, Search, Start Jam) if simple.

J12. Profile cards. On the Profile/Settings page the 3 small cards (Playlists, Liked, Requested) do nothing on tap. Liked -> Liked Songs list, Playlists -> all playlists list, Requested -> Requests screen. Also check the Requests screen opens from everywhere it is linked.

J13. Song Request art. In the Song Request section no album art loads for any song. Use the same thumbnail source and loader as the rest of the app (YouTube thumbnail for not-yet-added requests, /api/thumb with the token for added songs). Do not change anything else in Requests or Listen History; they are right.

J14. Admin crash. Admin panel > user > Edit > enable Pro > disable Pro crashes the app immediately. Fix it and make every admin user edit (Pro, role, limits, disable, any toggle) crash-proof: handle API errors and nulls, optimistic update with rollback, no crash on fast toggling. Add a unit test for that path. Otherwise do not change the admin panel.

J15. Startup skeleton. The loading skeleton at app start looks bad. Redesign it to match the real Home layout (greeting block, quick-pick grid, rows of square covers) with a soft shimmer in the current theme's surface colours, smooth crossfade into real content, no layout jump.

J16. Scroll smoothness and refresh rate. Scrolling feels jittery on the POCO F5 (120 Hz panel). Tune list performance: stable keys and contentType on every LazyColumn/LazyRow/LazyGrid, @Immutable/stable models, no heavy work or palette extraction during scroll, Coil with sized requests, crossfade and memory cache, remember derived state, avoid recomposing the whole screen on player position ticks (read position only where it is shown), baseline profile if simple. Make the window use the panel's highest refresh rate (pick the highest Display.Mode with the same resolution via preferredDisplayModeId, or Surface/Window frame rate) so Android doesn't cap the app at 60 Hz. Also make sure the debug build isn't the only one we measure: add a minified release build type signed with the debug key so the owner can install a release-speed APK (app-release.apk), and say in the final table which APK to install.
