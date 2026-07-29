#!/usr/bin/env bash
set -euo pipefail

# Downloads libstockfish.so from a GitHub Release asset -- kept out of git
# entirely since it's 108MB, over GitHub's 100MB hard per-file limit.
#
# Usage: ./scripts/fetch-stockfish.sh

# TODO: replace with the actual release tag once published, e.g.
#   https://github.com/<user>/Let-It-Chessify-apk/releases/download/native-libs/libstockfish.so
RELEASE_URL="https://github.com/<user>/<repo>/releases/download/<tag>/libstockfish.so"

DEST="android/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
MIN_EXPECTED_BYTES=$((90 * 1024 * 1024))  # sanity floor -- real file is ~108MB

mkdir -p "$(dirname "$DEST")"

echo "Fetching libstockfish.so from GitHub Release..."
curl -L --fail --progress-bar "$RELEASE_URL" -o "$DEST"

ACTUAL_BYTES=$(stat -c%s "$DEST" 2>/dev/null || stat -f%z "$DEST")  # Linux vs macOS stat
if [ "$ACTUAL_BYTES" -lt "$MIN_EXPECTED_BYTES" ]; then
    echo "ERROR: downloaded file is only ${ACTUAL_BYTES} bytes -- expected ~108MB." >&2
    echo "The download likely failed or hit an error page instead of the binary." >&2
    rm -f "$DEST"
    exit 1
fi

echo "OK: libstockfish.so downloaded ($(( ACTUAL_BYTES / 1024 / 1024 ))MB) -> $DEST"
