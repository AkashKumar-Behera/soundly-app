# Soundly Android release script: builds signed release APK, computes SHA-256,
# uploads APK + version.json to Cloudflare R2 (bucket: soundly-songs, prefix: app/).
# Run manually from C:\Development\soundly-android when ready to publish a release.

param(
    [string]$Bucket = "soundly-songs",
    [string]$BaseUrl = "https://soundly.zemx.in"
)

$ErrorActionPreference = "Stop"

# 1. Build signed release APK
.\gradlew.bat assembleRelease
if ($LASTEXITCODE -ne 0) { throw "Gradle assembleRelease failed" }

$apkPath = "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apkPath)) { throw "APK not found at $apkPath" }

# 2. Extract versionCode and versionName from app/build.gradle.kts
$gradle = Get-Content "app\build.gradle.kts" -Raw
$versionCode = [int]([regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value)
$versionName = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
if (-not $versionName) { throw "Could not parse versionName from app/build.gradle.kts" }

# 3. Compute SHA-256 and file size
$sha256 = (Get-FileHash -Path $apkPath -Algorithm SHA256).Hash.ToLowerInvariant()
$sizeBytes = (Get-Item $apkPath).Length
$apkFileName = "soundly-$versionName.apk"
$apkKey = "$Bucket/app/$apkFileName"
$versionKey = "$Bucket/app/version.json"

Write-Host "Uploading $apkFileName (versionCode=$versionCode, size=$sizeBytes, sha256=$sha256)..."

# 4. Upload APK first so version.json never points to a missing file
wrangler r2 object put $apkKey --file $apkPath --content-type "application/vnd.android.package-archive" --remote
if ($LASTEXITCODE -ne 0) { throw "Failed to upload APK to R2" }

# 5. Write and upload version.json
$meta = [ordered]@{
    versionCode = $versionCode
    versionName = $versionName
    apkUrl      = "$BaseUrl/app/$apkFileName"
    sha256      = $sha256
    sizeBytes   = $sizeBytes
    releasedAt  = (Get-Date).ToUniversalTime().ToString("o")
} | ConvertTo-Json
$tmpJson = [System.IO.Path]::GetTempFileName()
Set-Content -Path $tmpJson -Value $meta -Encoding UTF8

try {
    wrangler r2 object put $versionKey --file $tmpJson --content-type "application/json" --remote
    if ($LASTEXITCODE -ne 0) { throw "Failed to upload version.json to R2" }
} finally {
    Remove-Item $tmpJson -ErrorAction SilentlyContinue
}

Write-Host "Release $versionName ($versionCode) uploaded to R2 successfully."
