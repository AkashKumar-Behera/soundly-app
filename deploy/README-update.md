# Hosting app updates

The app reads `version.json` from `BuildConfig.UPDATE_URL` (default `https://soundly.zemx.in/app/version.json`) on start and at most every 4 hours on resume.

## Where to put the files
Any static HTTPS location works. Simplest: an R2 bucket (or the existing static route) serving
`/app/version.json` and `/app/soundly-<versionName>.apk`. Set `Content-Type: application/json` and `application/vnd.android.package-archive`, and allow `Range` requests (the app resumes downloads).

## Releasing a version
1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `./gradlew assembleRelease` -> `app/build/outputs/apk/release/app-release.apk`.
3. `sha256sum app-release.apk` and put it in `version.json` with the new `apkUrl`.
4. Upload the APK first, then `version.json`.
5. `minVersionCode` = the oldest build still allowed. Raise it to force everyone to update (blocking screen); leave it lower for an optional, dismissible prompt.

## Signing
Every release must be signed with the same key, otherwise Android refuses the update. Currently the debug keystore signs release builds; keep using the same one (or move to a real keystore once and never change it).
Nothing here is deployed by the app repo; upload by hand.
