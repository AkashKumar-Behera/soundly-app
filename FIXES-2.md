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

