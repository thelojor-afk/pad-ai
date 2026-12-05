# Offline speech engine integration

Status: implementation integrated in source. CI run `47457283132` passed Gradle compilation/unit tests and verified the packaged `arm64-v8a` native library. Follow-up code changes are being rechecked by CI. Real-device validation is still required.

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

JitPack is configured in `settings.gradle.kts`. The repository CI compiles/tests the source and now inspects the resolved AAR for `jni/arm64-v8a/*.so`. A successful ABI check confirms that the native ARM64 library is packaged in the dependency, but does not replace testing on the Redmi Pad SE.

## Remaining validation

1. Re-run CI after the latest lifecycle, accessibility, and UI responsiveness fixes; confirm compilation, unit tests, and sherpa-onnx `arm64-v8a` archive inspection pass.
2. Test model installation, insufficient-storage handling, checksum rejection, microphone permission denial, cancellation/interruption, empty speech, and Indonesian phrases.
3. Measure recognition latency and memory on the Redmi Pad SE.
4. Test recognition with Wi-Fi and mobile data disabled after model installation.
5. Validate offline Indonesian TTS separately. Android TTS may require a local Indonesian voice package.

Do not report standalone offline speech as complete until the app initializes the local model and passes an Indonesian microphone test on the target tablet with all network connectivity disabled.
