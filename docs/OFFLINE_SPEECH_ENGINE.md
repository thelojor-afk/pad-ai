# Offline speech engine integration gate

Status: research and integration preparation. The app does **not** yet contain a standalone ASR engine.

## What is verified

- The current app uses Android's `SpeechRecognizer` on-device API when Android reports it is available. `EXTRA_PREFER_OFFLINE` is only a preference; it does not install an offline language pack or guarantee Indonesian recognition.
- sherpa-onnx publishes Kotlin APIs for offline recognition and documents Android builds and microphone examples.
- sherpa-onnx's Kotlin API supports Whisper offline model configuration. Model files are loaded from filesystem paths, so they can live outside the APK and outside Git.
- The app manifest currently has no INTERNET permission. A first-time model download therefore must be an explicit separate installation step or use a user-selected local file; runtime recognition must not depend on network access.

## Integration rules

1. Pin one sherpa-onnx Android AAR release and verify that it contains `arm64-v8a` native libraries before adding the dependency.
2. Select a model only after verifying its model card, license, Indonesian language support, exact file list, file sizes, and checksums.
3. Keep model files in app-private storage. Download/import to temporary files, verify every file, then atomically move the complete model directory into place. Never mark a partial download as installed.
4. Keep model download/import separate from speech recognition. Recognition must work with Wi-Fi and mobile data disabled after installation.
5. Use a single-threaded or device-appropriate CPU configuration initially; measure latency and memory on the Redmi Pad SE before tuning.
6. Keep Android on-device recognition as an optional fallback only when it is explicitly available. Never silently fall back to a cloud recognizer.
7. Test microphone permission denial, missing/corrupt model files, interruption, cancellation, empty speech, Indonesian phrases, and process recreation.

## Not yet verified

- A specific Indonesian Whisper checkpoint and its exact ONNX files/checksums.
- The exact Android AAR coordinate and ABI contents for the selected pinned release.
- Real-time performance, memory use, and recognition quality on the target tablet.
- A complete offline TTS voice. Android TTS may require a separately installed local voice pack.

## Upstream references

- sherpa-onnx releases: https://github.com/k2-fsa/sherpa-onnx/releases
- sherpa-onnx Android and Kotlin documentation: https://k2-fsa.github.io/sherpa/onnx/
- sherpa-onnx Kotlin API examples: https://github.com/k2-fsa/sherpa-onnx/tree/master/sherpa-onnx/kotlin-api

Do not report standalone offline speech as complete until the app can initialize the selected local model and pass an on-device Indonesian microphone test with all network connectivity disabled.
