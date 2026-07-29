# Let It Chessify — Offline Android APK

This repo is a **native Android port** of [Let It Chessify](https://github.com/shivanshbtr/Let-It-Chessify) — a React/Vite web app that detects a chess position from a photo (via YOLOv8 pose + object detection and ONNX classifiers) and analyzes it with Stockfish.

The original project ships a Python (FastAPI) backend that the web frontend talks to over HTTP. **This repo keeps the original React UI almost entirely as-is**, but replaces the *entire* Python backend with a from-scratch **Kotlin** re-implementation running fully on-device via a custom [Capacitor](https://capacitorjs.com/) plugin — no server, no network dependency, works fully offline.

This document also makes one thing traceable: **Changes that were made only APK-specific**. None of which lives in, or are back-ported to, the original web project's `backend/` — that folder isn't modified here at all.

---

> **Just want to install the app, not build it yourself?** Grab the latest prebuilt APK from [`Latest-Build/`](./Latest-Build/README.md) instead — no setup required.

## Project layout

Only the parts that actually matter for understanding or building the project — generated/cache folders (`node_modules/`, `dist/`, `android/**/build/`, `.gradle/`, etc.) are omitted:

```
Let-It-Chessify-apk/
├── package.json, vite.config.js, capacitor.config.json, index.html
│
├── Latest-Build/
│   └── README.md                 # Google Drive link to the latest prebuilt APK
│
├── scripts/
│   ├── fetch-stockfish.sh        # downloads libstockfish.so (kept out of git, see Section 6)
│   └── fetch-stockfish.ps1
│
├── src/                          # React/Vite frontend (repo root, not frontend/)
│   ├── App.jsx, main.jsx, index.css
│   ├── api/
│   │   └── chessNative.ts        # Capacitor plugin bridge (replaces chess.js)
│   ├── components/
│   │   ├── UploadStep.jsx
│   │   ├── CropStep.jsx
│   │   ├── CornerConfirmStep.jsx
│   │   ├── BoardEditorStep.jsx
│   │   ├── TurnSelectStep.jsx
│   │   ├── AnalysisStep.jsx
│   │   ├── ScoreBar.jsx
│   │   └── StepIndicator.jsx
│   └── hooks/
│       └── useSquareFit.js
│
├── android/                      # Native Android project (Capacitor-generated)
│   ├── build.gradle              # project-level: JitPack repo for chesslib, Kotlin plugin
│   ├── settings.gradle, variables.gradle, gradle.properties
│   └── app/
│       ├── build.gradle          # module-level: onnxruntime, opencv, chesslib deps
│       └── src/main/
│           ├── AndroidManifest.xml
│           ├── java/com/letitchessify/offline/   # all ported Kotlin logic
│           │   ├── ChessOfflinePlugin.kt         # Capacitor plugin entry point
│           │   ├── ModelRunner.kt                # orchestrates the full pipeline
│           │   ├── CornerDetector.kt, PieceDetector.kt, YoloUtils.kt
│           │   ├── ChessboardGridDetector.kt, QuadDetectors.kt,
│           │   │   GridRefinement.kt, GridTier4Bbox.kt, GridTier5Periodicity.kt
│           │   ├── BoardMapper.kt, CornerOrdering.kt, Preprocessing.kt
│           │   ├── Classifier.kt, ChessFen.kt, StockfishEngine.kt
│           │   └── MainActivity.java
│           ├── assets/models/    # 8 bundled ONNX models + label maps
│           ├── jniLibs/arm64-v8a/libstockfish.so  # NOT committed -- fetched via scripts/fetch-stockfish.sh, see build guide
│           └── res/mipmap-*, drawable*, values/  # app icon, splash, strings
│
└── store-assets/
    └── play-store-icon-512.png   # Play Store listing icon (not a build asset)
```

---

## 1. Architecture

- **Repo layout differs from the original project's `frontend/`/`backend/` split.** This repo's React source lives directly at `src/` (repo root), alongside `package.json`, `vite.config.js`, and `capacitor.config.json` — there's no `frontend/` subfolder here. The native Android project lives in `android/`, generated via `npx cap add android` and synced into via `npx cap sync android`.
- **Frontend:** the original React/Vite app, moved to this repo's `src/` and wrapped with Capacitor. Component code is unchanged except where noted in Section 4.
- **Bridge:** `src/api/chessNative.ts` replaces the original project's `frontend/src/api/chess.js`. It registers a Capacitor plugin (`registerPlugin('ChessOffline')`) and mirrors the **same function names, params, and snake_case JSON response shapes** as the old FastAPI endpoints (`res.square_labels`, `corners` as `[[x,y], ...]`, etc.), so every React component that talks to the backend needed only a **1-line import swap**.
- **Native engine:** `android/app/src/main/java/com/letitchessify/offline/` — see the port map below.
- **Models:** bundled on-device in `android/app/src/main/assets/models/` (all 8 files — see Section 2).
- **Stockfish:** the official prebuilt `arm64-v8a` Android binary (not compiled from source), driven over UCI via `ProcessBuilder`/stdin-stdout — the same protocol the original `engine.py` used. At 108MB, it's over GitHub's 100MB hard per-file limit, so it's **not committed to this repo** — it's hosted as a GitHub Release asset and fetched into `android/app/src/main/jniLibs/arm64-v8a/libstockfish.so` via `scripts/fetch-stockfish.sh` (or `.ps1` on Windows) as part of first-time setup. See Section 6.

---

## 2. Python → Kotlin backend port (all 9 original backend files, fully ported)

The original `backend/` FastAPI service does not exist in this repo. Every file was re-implemented natively:

| Original Python                                      | Kotlin file                                                                                                                                                                                                                                        | Notes                                                                                                                                                                                                                                                |
| ---------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `engine.py`                                        | `StockfishEngine.kt`                                                                                                                                                                                                                             | Full UCI wrapper: multipv parsing, mate-score edge cases, White-POV score conversion, sigmoid`cp_to_bar`, streaming analysis (`analyzeStream`), and SAN move-notation generation (see Section 4).                                                |
| `fen.py`                                           | `ChessFen.kt`                                                                                                                                                                                                                                    | Fully self-contained, no external chess library needed for FEN construction.                                                                                                                                                                         |
| `classifier.py`                                    | `Classifier.kt`                                                                                                                                                                                                                                  | ONNX Runtime inference for both classifier models, lazy-loaded.                                                                                                                                                                                      |
| `preprocessing.py`                                 | `Preprocessing.kt`                                                                                                                                                                                                                               | Both preprocessing recipes ported exactly (synthetic: grayscale→normalize→CLAHE; physical: HSV→CLAHE-on-V→grayscale). Android OpenCV is BGR by default vs. Python's PIL RGB — reconciled and flagged in code comments.                          |
| `classical_cv.py` (`order_corners`)              | `CornerOrdering.kt`                                                                                                                                                                                                                              | Small shared corner-ordering helper used across the pipeline.                                                                                                                                                                                        |
| `board_mapper.py`                                  | `BoardMapper.kt`                                                                                                                                                                                                                                 | Homography via`Calib3d.findHomography` / `Core.perspectiveTransform`.                                                                                                                                                                            |
| `corner_detector.py` (YOLOv8n-pose)                | `CornerDetector.kt`                                                                                                                                                                                                                              | Ultralytics' invisible pre/postprocessing (letterbox, NMS, keypoint decode) manually reimplemented.                                                                                                                                                  |
| `piece_detector.py` (YOLOv8)                       | `PieceDetector.kt`                                                                                                                                                                                                                               | Same reimplementation work as above, for piece detection.                                                                                                                                                                                            |
| shared YOLO pre/post logic                           | `YoloUtils.kt`                                                                                                                                                                                                                                   | Letterbox preprocessing + NMS (ONNX Runtime provides neither).                                                                                                                                                                                       |
| `chessboard_grid_segmentation.py` (5-tier cascade) | `ChessboardGridDetector.kt` (Tier 1 + fallback), `QuadDetectors.kt` (Tiers 2–3), `GridRefinement.kt` (shared refinement/scoring), `GridTier4Bbox.kt` (Tier 4), `GridTier5Periodicity.kt` (Tier 5, FFT-autocorrelation via `Core.dft`) | All 5 tiers ported in full.`_refine_grid_tilt` and `_expand_edges_if_undershooting` were **deliberately not ported** — they're disabled by default in the original Python too, so this matches upstream behavior rather than being a gap. |
| — (orchestration only)                              | `ModelRunner.kt`                                                                                                                                                                                                                                 | Wires every ported class together end-to-end.                                                                                                                                                                                                        |
| — (plugin entry point)                              | `ChessOfflinePlugin.kt`                                                                                                                                                                                                                          | `@CapacitorPlugin(name = "ChessOffline")` exposing `detectCorners`, `classify`, `analyze`, `analyzeStream`/`cancelAnalyzeStream`, `editFen`, `refineCorners`, `health`, and `savePgnToDownloads` (Section 4).                    |

**Models:** 0 retrained, 2 reformatted. Both classifier `.onnx` files are byte-identical copies of the original. Both YOLO `.pt` files were exported via `yolo export model=best.pt format=onnx` — a format conversion only (identical weights/architecture), done to confirm real output tensor shapes for the Kotlin decoding logic (`corner_detector: (1,17,8400)`, `piece_detector: (1,5,8400)`).

---

## 3. Mobile-specific UI/UX work

These exist only in this repo's frontend, layered on top of the original components:

- **Responsive mobile layout** — desktop's sidebar step indicator replaced with a horizontal progress bar + back button navigation (`StepIndicator.jsx`).
- **Home screen entry points relocated** — the three ways to start an analysis (start from scratch, Import PGN, Import FEN) sit as a right-side icon strip in the original webapp; moved to a bottom row on mobile, since there's no spare width for a side strip on a phone screen (`UploadStep.jsx`).
- **Export PGN / Generate FEN wrapped onto their own centered row** — these two buttons share the same row as the other Analysis controls in the original webapp; on mobile they wrap onto their own row below the rest and are center-aligned, since keeping them inline would run the row off the edge of a phone screen (`AnalysisStep.jsx`).
- **`ScoreBar.jsx`** — rebuilt as a horizontal, rotated variant (vs. desktop's vertical bar) to fit phone width.
- **Board Editor UI changes** — Piece palette was fixed to a single row of 12 pieces at bottom using `flex-1` + `min-w-0` so it compresses to fit rather than overflowing. Detected board kept intact at center. Original Image for reference is now kept hidden until user click on 'show original photo for reference', upon clicking a small refrence image pops similarly like a dropdown above the detected board, looking at which user can verify detected position and edit any misclassified pieces.
- **Native camera + crop** (`UploadStep.jsx`) — Capacitor Camera integration with crop functionality and a gallery-picker fallback.
- **Corner-drag magnifier loupe** — 2.5x zoom loupe with crosshair while dragging a detected corner, to avoid the user's finger blocking the target (same UX pattern as iOS/Android text-selection handles).
- **Streaming analysis** (`analyzeStream`) — the original web app's `/ws/analyze` WebSocket streaming re-implemented as a Capacitor callback-style plugin method (`StockfishEngine.kt` + `ChessOfflinePlugin.kt` + `chessNative.ts`), since there's no server for a WebSocket to connect to inside the APK.
- **native PGN download** (`AnalysisStep.jsx` + `ChessOfflinePlugin.kt::savePgnToDownloads`) — writes straight into the public Downloads collection via `MediaStore` (Android 10+, no permission needed) with a legacy direct-file fallback for Android 9 and below.
- **PGN file picker fix** (`UploadStep.jsx`) — the import `<input type="file">`'s `accept` attribute was widened to `*/*`. Android's document picker builds its filter from MIME types, not extensions, and `.pgn` has no registered MIME type on Android — so the old `accept=".pgn,text/plain"` was silently filtering the picker down to `.txt` files only. Content is still validated by `chess.js` immediately after reading.
- **App icon** — a custom launcher icon (legacy + Android 8+ adaptive icon, all 5 density buckets) generated from a finalized icon image, including a proper alpha-transparency cutout of its rounded-corner background and mild RGB-only unsharp masking to counteract resize softening.

---

## 4. Real bugs found and fixed during/since the port

1. **ONNX external-data files** (`.onnx` + `.onnx.data` pairs) can't load from an in-memory byte array on Android — `Classifier.kt` copies both files from `assets` to app storage and loads by path instead.
2. **Tier 4 destructuring bug** — was unpacking a 3-value result as a `Pair`; needed `Triple`. Would not have compiled.
3. **`autocropBorders` loop bug** — the stability check was only skipping one iteration instead of breaking the loop entirely.
4. **Response-shape mismatch** — an early camelCase Kotlin/TS response shape didn't match what React components actually read; rewritten to match the original `main.py` contract exactly (snake_case, `corners` as `[[x,y],...]`).
5. **SAN notation gap** — `StockfishEngine.kt` had no real SAN converter (no `python-chess` equivalent in Kotlin), so best/2nd/3rd move suggestions in Analysis showed raw UCI (`e2e4`, `g1f3`) instead of real notation, even though the PGN/move-list panel showed correct notation. **Fixed:** `uciToMove` now correctly builds a promotion `Move` for 5-character UCI strings like `e7e8q` (previously silently dropped the promotion piece, producing an invalid `Move`), and `sanForUciMove` builds a `MoveList` from the position, adds the move, and reads back `toSanArray()` — `Move.getSan()` is only ever populated by chesslib when a move came from parsing a PGN, never from a move built from a UCI string.
6. **Score bar sign flipping** — UCI's `score cp` is relative to whoever's turn it is, not always White; an eval bar that flips every ply was fixed with proper sign conversion.
7. **Corner-reordering logic (`order_corners`)** — verified to match Python exactly; investigated as a suspected divergence, confirmed not one.

---

## 5. Known, intentional divergences from the original Python pipeline

- **Tier 1 Gaussian blur widened from `(3,3)` to `(5,5)`** — raw, uncompressed high-resolution camera photos were found to cause wrong classification even on the *original Python pipeline* when tested directly (real sensor-noise sensitivity, not a Kotlin bug). Widening the pre-Canny blur is a small, reversible, zero-cost way to suppress that noise before edge detection. Tier 3 already used `(5,5)` in the original Python, so no change was needed there.
- **Transport-level image compression kept as-is** (capped at 1100px, JPEG quality 70) — this was investigated and ruled out as a cause; Tier 1 already internally downscales to 750px regardless of input size (ported identically from Python), so the pre-cap barely matters.
- **A float→uint8 truncation difference between Python and OpenCV's default behavior** exists and is documented as a known, low-impact divergence.

---

## 6. Building from source

### Prerequisites

- **Node.js** (any recent LTS) and npm
- **JDK 21** — required by Capacitor's `capacitor-android` module. If your system JDK is older (JDK 17 is a common current default and will trigger this), point `JAVA_HOME` at Android Studio's bundled JBR instead of installing a separate JDK:

  ```powershell
  # Windows PowerShell, current session only
  $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
  ```

  (set it permanently via System Environment Variables if you don't want to re-run this every session)

  **Symptom if you skip this:** `./gradlew assembleDebug` fails with
  ```
  Cannot find a Java installation on your machine (Windows ...) matching:
  {languageVersion=21, vendor=any vendor, implementation=vendor-specific, nativeImageCapable=false}.
  Toolchain download repositories have not been configured.
  ```
  That's Gradle confirming it found a JDK, just not a 21 — the fix above resolves it. Verify `JAVA_HOME` actually points at a 21 before rebuilding:
  ```powershell
  & "$env:JAVA_HOME\bin\java.exe" -version
  ```
- **Android Studio** *(optional)* — includes the Android SDK, emulator, and auto-generates a working `local.properties`, all in one step. Not required — see the CLI-only alternative in step 2 below if you'd rather skip it entirely.
- **Kotlin 2.1.0+** — already pinned in the project's root `build.gradle`, no separate install needed
- A **physical Android device** for testing engine analysis — Stockfish is bundled only for `arm64-v8a` (covers virtually all real Android phones from the last ~8 years), so it won't run on the default `x86_64` emulator

### First-time setup

1. **Clone and install JS dependencies:**

   ```bash
   git clone https://github.com/shivanshbtr/Let-It-Chessify-apk.git
   cd Let-It-Chessify-apk
   npm install
   ```
2. **Point Gradle at your Android SDK.** Easiest way is to open `android/` in Android Studio once — it generates `android/local.properties` with the correct `sdk.dir` for your machine automatically (this file is gitignored, since the path is machine-specific). Let Gradle finish its initial sync, then you're free to build from the CLI afterward if you prefer.

   **Do you Prefer never opening Android Studio at all?** That's fine too — nothing about the build actually requires it:

   - **If you already have the Android SDK installed some other way**, write `local.properties` yourself. This file is parsed as a **Java Properties file**, where backslash is an escape character — so use forward slashes for the path even on Windows, rather than a literal `C:\Users\...\Sdk` (which would get mis-parsed):
     ```bash
     # macOS
     echo "sdk.dir=/Users/<you>/Library/Android/sdk" > android/local.properties
     # Linux
     echo "sdk.dir=/home/<you>/Android/Sdk" > android/local.properties
     ```
     ```powershell
     # Windows PowerShell -- note forward slashes despite being a Windows path
     Set-Content -Path android/local.properties -Value "sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk"
     ```
   - **Or skip the file entirely** by setting `ANDROID_SDK_ROOT` instead — Gradle's Android plugin picks it up automatically, no `local.properties` needed (this is what CI pipelines do):

     ```powershell
     $env:ANDROID_SDK_ROOT = "C:\Users\<you>\AppData\Local\Android\Sdk"   # PowerShell example
     ```
   - **If you don't have the SDK at all and never want the full IDE:** grab Google's standalone ["command line tools only"](https://developer.android.com/studio#command-tools) package, unzip it, then pull just what's needed via `sdkmanager`:

     ```bash
     sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
     ```

     (match the version numbers to whatever `compileSdkVersion`/`targetSdkVersion` `android/variables.gradle` specifies)
3. **Fetch the Stockfish binary** — kept out of git (108MB, over GitHub's 100MB per-file limit), hosted as a GitHub Release asset instead:

   ```bash
   ./scripts/fetch-stockfish.sh        # macOS / Linux / Git Bash / WSL
   ```

   ```powershell
   .\scripts\fetch-stockfish.ps1       # Windows PowerShell
   ```

   Both scripts create the target folder automatically and verify the download actually completed (~108MB) before finishing, so a broken/interrupted download fails loudly instead of silently leaving a corrupt `.so` in place. Only needs to be run once — the file persists locally after that.

   **Windows: if `.ps1` refuses to run,** you'll see:
   ```
   ...fetch-stockfish.ps1 is not digitally signed. You cannot run this script on the current system.
   ```
   This is PowerShell's default execution policy blocking unsigned scripts — it's not a problem with the script itself. Bypass it for just this one run:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\fetch-stockfish.ps1
   ```
   Or fix it once for your account so this never comes up again for any local script, not just this one:
   ```powershell
   Set-ExecutionPolicy -Scope CurrentUser -ExecutionPolicy RemoteSigned
   ```

### Build the APK

```bash
npm run build          # builds the React app into dist/
npx cap sync android   # copies dist/ into android/app/src/main/assets/public,
                        # and syncs any Capacitor plugin changes
cd android
./gradlew assembleDebug
```

Run `./gradlew clean` first if you've changed any Gradle/dependency configuration since the last build.

**Output:** `android/app/build/outputs/apk/debug/app-debug.apk` — install it directly on a connected device via `adb install android/app/build/outputs/apk/debug/app-debug.apk`, or drag it onto an emulator window (engine analysis won't work on emulator — see Prerequisites).

If you *are* using Android Studio, opening `android/` and hitting **Run** (once `npx cap sync android` has been run at least once) handles the Gradle build and device install in one step — a convenient shortcut if you're also making native code changes, but not required.

### Notes

- `com.github.bhlangonijr:chesslib` resolves via **JitPack** (declared in the root `build.gradle`'s `allprojects.repositories`), since it isn't published to Maven Central — no action needed, just flagging why that repo entry is there.
- Re-run `npm run build && npx cap sync android` any time you change frontend code — the native build reads from the *synced* `assets/public/` copy, not `src/` directly.

---

## 7. Feature Resemblance to original source

The React component tree, styling, and game logic are otherwise mostly the same as [the original web project](https://github.com/shivanshbtr/Let-It-Chessify). If you're comparing the two repos, everything **not** listed above should be nearly identical to upstream at the point this was forked.

[The logical flow of app and every design logic (e.g. CV pipeline, pipelines for position detection,etc.) ,every feature (e.g. position scanning, fen, pgn, etc.) is functionally same and provide mostly same results as the **Initial project:** https://github.com/shivanshbtr/Let-It-Chessify]

---

## 8. LICENSE

MIT License
