# More from the owner (after FIXES-2.md J1-J16)

J16 update: the app already runs at 120 Hz, so skip the display-mode part. The lag is from the UI: focus fully on recompositions, stable keys/types, image decode off the main thread with placeholders and caching, and heavy modifiers (blur, big shadows, per-frame alpha) on scrolling items. Still add the minified release build.

J17. On-device caches with limits in Settings.
- Images: persistent Coil disk cache for all covers, thumbnails and avatars. Settings > Storage gets an "Image cache" size limit (500 MB, 1 GB, 2 GB, 4 GB; default and minimum 500 MB), used size, and Clear.
- Songs: when a song is played to the end (or about 90%+), keep it automatically in an auto-cache (Media3 SimpleCache / CacheDataSource with LRU eviction, or a separate auto-cache folder) so it plays offline later. Separate from manual "Save for offline" downloads, which are never evicted. Settings gets a "Song cache" limit (500 MB min, default 1 GB, up to 8 GB), used size, song count, Clear. Offline mode and Library also show auto-cached songs (e.g. "Recently cached"). Wi-Fi-only applies to manual downloads only.

J18. In-app mandatory update (sideloaded app, no Play Store).
- On start (and on resume, at most every few hours) fetch a small JSON from a configurable URL (BuildConfig UPDATE_URL, default https://soundly.zemx.in/app/version.json): versionCode, versionName, minVersionCode, apkUrl, sha256, notes.
- versionCode below minVersionCode: full-screen blocking "Update required" screen. Only newer: dismissible sheet. Download the APK inside the app with progress (resumable), verify sha256, then an Install button (PackageInstaller session or FileProvider ACTION_VIEW). Guide the user once to allow "Install unknown apps" for Soundly. Same signing key across versions; note it in README.
- Do NOT touch the web repo or deploy. Put the server side in this repo: deploy/app/version.json example and deploy/README-update.md saying where to host version.json and the APK (R2 path or static route) and how to bump versions. Bump versionCode properly in build.gradle.kts from now on.

J19. Import a Spotify playlist (entry in Settings and in Library's + menu).
- User pastes a Spotify playlist link. First, with no Spotify developer account: fetch the public embed page (open.spotify.com/embed/playlist/<id>) and read the track list (title, artists, duration) from its embedded JSON; say how many tracks were read and handle the embed's limits.
- Match each track against the Soundly library (/api/songs search by title + artist, fuzzy, ignore "feat.", "Remastered" etc.), show matched and not found, let the user name the playlist, create it in Soundly and add the matched songs. For not-found tracks offer Request (existing request flow) for the selected ones.
- Optional second path: if Spotify app keys are present in the git-ignored local config, use the Web API client-credentials flow for full playlists. Never commit or log the keys; leave them empty.

J19 refinement: match Spotify tracks by title AND artist AND duration (within about 3 seconds), so a live, cover, remix or sped-up version is never picked over the original. Show the chosen match's duration next to Spotify's, and mark uncertain matches for the user to confirm.

J20. On-device YouTube engine (replaces the auto song cache idea in J17 for songs).
- Add NewPipeExtractor (TeamNewPipe, via JitPack) to the app and use it to get YouTube audio stream URLs on the phone, so YouTube search results and requested songs can be played directly in the app without the server downloading them first. Play through the same ExoPlayer, queue, notification and lyrics.
- Stream by default; nothing goes to the server while just listening.
- Only when a YouTube song is played to the end (or about 90%+), save it on the device (song cache from J17, LRU limited) and upload it to the Soundly backend so it joins the library permanently. Read the web API source (read only) to find the existing route for adding a song (YouTube add/request approve/admin upload to R2). If there is a route that fits, use it with the user's token and respect roles (who may add songs). If none fits, do NOT change the web repo: build the client side behind a flag and write the needed endpoint spec to deploy/README-upload.md.
- Songs already in the Soundly library keep streaming from /api/stream as now.
- Report the caveats plainly: NewPipeExtractor can break when YouTube changes and needs library updates (the in-app update from J18 helps), YouTube's terms do not allow downloading, stream URLs expire, some videos are age or region locked.

J21. Home carousel. For the Home "Suggested playlists" (and similar big-card rows), use the Material 3 carousel behaviour (HorizontalMultiBrowseCarousel / HorizontalUncontainedCarousel from androidx.compose.material3 carousel): the front card is large (hero), swiping expands the next card into its place, the rest shrink to narrow masked cards at the edge. Only the carousel behaviour; keep Soundly's own card design, dark base and green/theme accent.

J22. Bottom nav labels. Only the selected tab shows its label, inside the active pill with its icon; other tabs show only the icon (alwaysShowLabel = false or equivalent), animated smoothly when switching. Keep the J6 tap feel.

J23. Mini player play button. Wrap the mini player's play/pause button in the Material 3 Expressive wavy circular progress indicator showing song progress (wavy while playing, flat when paused), with the indeterminate expressive spinner while buffering/loading. Pause icon inside while playing. Theme accent colours.

J24. Icons. The current icons look plain. Switch the whole app to one consistent polished set: Material Symbols Rounded (variable font, same ligature names), filled variant for active states (selected nav tab, liked heart, playing), weight around 400, optical size matched to size. Check every screen for a mixed or missing icon. Keep the dark + green look.

J25. Jam chat. Add a chat panel inside Jam: people in the same room can send short text messages, see who wrote what (real names/avatars from the room), and attach/tag a song to a message ("play this"). Tapping a tagged song adds it to the room's shared queue (or plays it next if you are allowed). Smooth M3 sheet or split layout that does not hide the player controls; unread badge when the panel is closed.
- First read the web rooms WebSocket server (api/src/routes/rooms.ts and the room durable object or types; read only). If the socket already relays a chat or generic broadcast message type, use it (ephemeral chat for the life of the room, no database) and keep it compatible with the web client.
- If it does not, do NOT change the web repo: build the app side behind a flag and write the exact server change (message types, optional D1 table for history, route) in deploy/README-jam-chat.md for the owner to approve and deploy.

J26. Navigation from nested screens (bug on the installed build). From Settings, tapping the Jam tab did nothing; Back then showed Profile, tapping Jam still did nothing; one more Back went to Home. Fix the nav graph: every bottom nav tab must open instantly from any nested or detail screen (Settings, Profile, Admin, Requests, Wrapped, Storage, playlist, artist, etc.), each tab keeps its own back stack (saveState/restoreState with popUpTo the start destination, launchSingleTop), tapping the current tab pops it to its root, and Back is predictable (inside a tab it goes back within that tab, at a tab root it goes to Home, at Home it exits). Check where Settings and Profile live in the graph; if they sit outside the tab graphs, move them into the right tab. Add a navigation unit or Robolectric test for these exact steps.
