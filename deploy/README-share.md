# Song share links

The app shares `https://soundly.zemx.in/song/<songId>` and opens it (App Link `/song/` plus `soundly://song/<songId>`).

**The web app has no song page.** Its routes (read only, `src/App.tsx`) are index, search, library, artists, artist/:name, category/:label, playlist/:id, requests, settings, storage, history, admin, wrapped, games, room/:code. Any other path redirects to `/`. So on a phone without the app the link lands on the web home page.

Needed on the web side (not done here): a `song/:id` route that opens the song (or plays it after sign in), and `/song/*` served by the same worker so the App Links file applies.

`deploy/assetlinks.json` already covers the whole host; once the app is installed with the matching signing key, Android opens `/song/` and `/room/` links in the app (after verification; until then a one-time "open with" prompt may appear).
