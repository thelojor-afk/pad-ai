package com.padseai.assistant.voice

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Fully on-device Indonesian Whisper ASR.
 * The model must first be installed by IndonesianModelInstaller.
 */
class OfflineSpeechController(private val context: Context) {
    private val installer = IndonesianModelInstaller(context)
    private val executor = Executors.newSingleThreadExecutor()
    private val recording = AtomicBoolean(false)
    private val destroyed = AtomicBoolean(false)
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var recognizer: OfflineRecognizer? = null

    fun isOfflineEngineAvailable(): Boolean = installer.isInstalled()

    fun installModel(
        onProgress: (Int, String) -> Unit,
        onComplete: (Result<Unit>) -> Unit
    ) {
        if (destroyed.get()) {
            onComplete(Result.failure(IllegalStateException("Asisten sudah ditutup.")))
            return
        }
        installer.install(
            onProgress = { onProgress(it.percent, it.currentFile) },
            onComplete = { result -> onComplete(result.map { Unit }) }
        )
    }

    fun listen(onText: (String) -> Unit, onStatus: (String) -> Unit) {
        if (destroyed.get()) {
            onStatus("Asisten sedang ditutup. Buka ulang Pad AI.")
            return
        }
        if (!recording.compareAndSet(false, true)) {
            onStatus("Mikrofon sedang digunakan.")
            return
        }

        try {
            executor.execute {
            var recorder: AudioRecord? = null
            try {
                if (!isOfflineEngineAvailable()) {
                    onStatus("Model suara Indonesia belum dipasang. Buka Pengaturan lalu unduh model terlebih dahulu.")
                    return@execute
                }
                onStatus("Menyiapkan mesin suara lokal...")
                val localRecognizer = getRecognizer()
                val sampleRate = 16_000
                val minBuffer = AudioRecord.getMinBufferSize(
                    sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
                )
                check(minBuffer > 0) { "Konfigurasi audio mikrofon tidak didukung." }
                val bufferSize = maxOf(minBuffer, sampleRate * 2 / 2)
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
                check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Mikrofon gagal diinisialisasi." }
                audioRecord = recorder
                val samples = ArrayList<Float>(sampleRate * 8)
                val buffer = ShortArray(1024)
                var speechStarted = false
                var silenceMs = 0L
                var totalMs = 0L
                onStatus("Mendengarkan secara offline...")
                recorder.startRecording()

                while (recording.get() && totalMs < MAX_RECORDING_MS) {
                    val count = recorder.read(buffer, 0, buffer.size)
                    if (count < 0) {
                        if (!recording.get()) break
                        error("Pembacaan mikrofon terhenti (kode audio $count). Coba mulai ulang mikrofon.")
                    }
                    if (count == 0) continue
                    var energy = 0.0
                    for (i in 0 until count) energy += buffer[i].toDouble() * buffer[i].toDouble()
                    val rms = sqrt(energy / count)
                    if (rms >= SPEECH_RMS_THRESHOLD) {
                        speechStarted = true
                        silenceMs = 0L
                    } else if (speechStarted) {
                        silenceMs += count * 1000L / sampleRate
                    }
                    for (i in 0 until count) samples.add(buffer[i] / 32768.0f)
                    totalMs += count * 1000L / sampleRate
                    if (speechStarted && silenceMs >= END_SILENCE_MS) break
                }

                if (!recording.get()) {
                    onStatus("Mendengarkan dihentikan.")
                } else if (!speechStarted || samples.size < sampleRate / 3) {
                    onStatus("Belum terdengar ucapan. Coba bicara lebih dekat ke mikrofon.")
                } else {
                    onStatus("Memproses suara di perangkat...")
                    val pcm = FloatArray(samples.size) { samples[it] }
                    val stream = localRecognizer.createStream()
                    try {
                        stream.acceptWaveform(pcm, sampleRate)
                        localRecognizer.decode(stream)
                        val phrase = localRecognizer.getResult(stream).text.trim()
                        if (phrase.isBlank()) onStatus("Ucapan belum dikenali. Coba ulangi lebih jelas.")
                        else onText(phrase)
                    } finally {
                        stream.release()
                    }
                }
            } catch (_: SecurityException) {
                onStatus("Izin mikrofon belum diberikan.")
            } catch (error: Exception) {
                if (!recording.get()) onStatus("Mendengarkan dihentikan.")
                else onStatus("Mesin suara offline gagal: ${error.message ?: "kesalahan tidak diketahui"}")
            } finally {
                try { recorder?.stop() } catch (_: Exception) {}
                recorder?.release()
                audioRecord = null
                recording.set(false)
            }
            }
        } catch (_: RejectedExecutionException) {
            recording.set(false)
            onStatus("Mesin suara sedang ditutup. Buka ulang Pad AI.")
        }
    }

    private fun getRecognizer(): OfflineRecognizer {
        recognizer?.let { return it }
        val directory = File(installer.modelDirectoryPath())
        val whisper = OfflineWhisperModelConfig(
            encoder = File(directory, "tiny-id-encoder.onnx").absolutePath,
            decoder = File(directory, "tiny-id-decoder.onnx").absolutePath,
            language = "id",
            task = "transcribe"
        )
        val model = OfflineModelConfig(
            whisper = whisper,
            tokens = File(directory, "tiny-id-tokens.txt").absolutePath,
            numThreads = 2,
            debug = false,
            provider = "cpu",
            modelType = "whisper"
        )
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
            modelConfig = model,
            decodingMethod = "greedy_search"
        )
        return OfflineRecognizer(config = config).also { recognizer = it }
    }

    fun stop() {
        recording.set(false)
        try { audioRecord?.stop() } catch (_: Exception) {}
    }

    fun destroy() {
        if (!destroyed.compareAndSet(false, true)) return
        stop()
        installer.close()
        // Release native recognizer only after any active decode task has left the
        // single-thread executor, avoiding a release/decode race.
        try {
            executor.execute {
                try { recognizer?.release() } catch (_: Exception) {}
                recognizer = null
            }
            executor.shutdown()
        } catch (_: RejectedExecutionException) {
            try { recognizer?.release() } catch (_: Exception) {}
            recognizer = null
        }
    }

    companion object {
        private const val SPEECH_RMS_THRESHOLD = 550.0
        private const val END_SILENCE_MS = 900L
        private const val MAX_RECORDING_MS = 12_000L
    }
}
