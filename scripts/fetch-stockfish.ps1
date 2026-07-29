# Downloads libstockfish.so from a GitHub Release asset -- kept out of git
# entirely since it's 108MB, over GitHub's 100MB hard per-file limit.
#
# Usage: .\scripts\fetch-stockfish.ps1

# TODO: replace with the actual release tag once published, e.g.
#   https://github.com/<user>/Let-It-Chessify-apk/releases/download/native-libs/libstockfish.so
$ReleaseUrl = "https://github.com/<user>/<repo>/releases/download/<tag>/libstockfish.so"

$Dest = "android/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
$MinExpectedBytes = 90MB  # sanity floor -- real file is ~108MB

New-Item -ItemType Directory -Force -Path (Split-Path $Dest) | Out-Null

Write-Host "Fetching libstockfish.so from GitHub Release..."
Invoke-WebRequest -Uri $ReleaseUrl -OutFile $Dest

$ActualBytes = (Get-Item $Dest).Length
if ($ActualBytes -lt $MinExpectedBytes) {
    Write-Error "Downloaded file is only $ActualBytes bytes -- expected ~108MB. The download likely failed or hit an error page instead of the binary."
    Remove-Item $Dest -Force
    exit 1
}

Write-Host "OK: libstockfish.so downloaded ($([math]::Round($ActualBytes / 1MB))MB) -> $Dest"
