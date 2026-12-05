# Offline speech engine integration

Status: implementation integrated in source; CI has passed for commit `fbc4b90`, but subsequent changes and real-device validation are still required.

## Implemented in the app

- Replaced Android `SpeechRecognizer` dependency with sherpa-onnx offline Whisper recognition.
- Added an explicit model download action in Settings. The model is stored in app-private storage, not inside the APK.
- The installer checks available storage before downloading, then checks each downloaded file's exact byte size and SHA-256 before moving it into place.
- Recognition uses a local CPU recognizer with Indonesian language and transcription task settings. Network access is used only by the explicit first-time model download; recognition itself does not call a cloud service.
- Added microphone capture at 16 kHz mono and silence-based end-of-utterance detection.
- Existing voice-command parser and accessibility screen-reading path remain separate from speech recognition.

## Model source verified

Model: `sankity/sherpa-onnx-whisper-tiny-id` on Hugging Face.

- Indonesian fine-tuned Whisper Tiny ONNX export.
- Model card states Apache-2.0 licensing.
- Three files are pinned in `IndonesianModelInstaller.kt` by byte size and SHA-256:
  - `tiny-id-encoder.onnx`
  - `tiny-id-decoder.onnx`
  - `tiny-id-tokens.txt`
- Total download: 152,943,833 bytes (about 146 MiB).

Source: https://huggingface.co/sankity/sherpa-onnx-whisper-tiny-id

## Runtime dependency

The Android sample for sherpa-onnx v1.13.5 uses this JitPack coordinate:

```kotlin
implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:1.13.5")
```

JitPack is configured in `settings.gradle.kts`. The dependency must still pass this repository's CI build and Android ABI checks before the integration is considered validated.

## Remaining validation

1. Re-run Gradle compilation and unit tests after the latest storage-preflight and documentation changes.
2. Confirm the packaged native library includes `arm64-v8a`.
3. Test model installation, insufficient-storage handling, checksum rejection, microphone permission denial, cancellation/interruption, empty speech, and Indonesian phrases.
4. Measure recognition latency and memory on the Redmi Pad SE.
5. Test recognition with Wi-Fi and mobile data disabled after model installation.
6. Validate offline Indonesian TTS separately. Android TTS may require a local Indonesian voice package.

Do not report standalone offline speech as complete until the app initializes the local model and passes an Indonesian microphone test on the target tablet with all network connectivity disabled.
