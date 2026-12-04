package com.padseai.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class OfflineSpeechController(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null

    fun isOfflineEngineAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    fun listen(onText: (String) -> Unit, onStatus: (String) -> Unit) {
        if (!isOfflineEngineAvailable()) {
            onStatus("Mesin pengenalan suara offline bawaan tidak tersedia. Tidak ada koneksi internet yang digunakan.")
            return
        }

        try {
            stop()
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { onStatus("Mendengarkan...") }
                    override fun onBeginningOfSpeech() { onStatus("Suara terdeteksi...") }
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() { onStatus("Memproses suara...") }
                    override fun onError(error: Int) {
                        onStatus(errorMessage(error))
                        stop()
                    }
                    override fun onResults(results: Bundle?) {
                        val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (phrase.isNullOrBlank()) onStatus("Belum ada ucapan yang dikenali.")
                        else onText(phrase)
                        stop()
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }
                startListening(request)
            }
        } catch (_: SecurityException) {
            onStatus("Izin mikrofon belum diberikan.")
            stop()
        } catch (_: Exception) {
            onStatus("Mesin suara offline gagal dimulai. Periksa dukungan bahasa offline perangkat.")
            stop()
        }
    }

    fun stop() {
        try { recognizer?.cancel() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
    }

    private fun errorMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Terjadi masalah pada audio mikrofon."
        SpeechRecognizer.ERROR_CLIENT -> "Pengenalan suara dihentikan."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mikrofon belum diberikan."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Layanan pengenal meminta jaringan. Pad AI tidak beralih ke mode online."
        SpeechRecognizer.ERROR_NO_MATCH -> "Ucapan belum dikenali. Coba bicara lebih jelas."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mesin suara sedang sibuk. Coba lagi sebentar."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Tidak ada suara yang terdeteksi."
        else -> "Pengenalan suara gagal (kode $error)."
    }

    fun destroy() = stop()
}
