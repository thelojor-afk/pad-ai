package com.padseai.assistant.voice

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Downloads the Indonesian Whisper model into app-private storage.
 * Recognition itself is fully local; INTERNET is only used by this installer.
 */
class IndonesianModelInstaller(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val installInProgress = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    @Volatile private var activeConnection: HttpURLConnection? = null
    private val modelDirectory = File(appContext.filesDir, "speech-models/whisper-tiny-id")

    data class Progress(val downloadedBytes: Long, val totalBytes: Long, val currentFile: String) {
        val percent: Int get() = if (totalBytes <= 0L) 0 else ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
    }

    private data class ModelFile(val name: String, val bytes: Long, val sha256: String)

    private val files = listOf(
        ModelFile("tiny-id-encoder.onnx", 37_634_686L, "6f26efab2fbe9d88bb00f8a72e8fd9b57baf4209c0b2662d35169a59e907bcdc"),
        ModelFile("tiny-id-decoder.onnx", 114_492_417L, "2a445dae36318dc462091acf540a117e950ea9c7cfb6ee5731dfd99ac42f06ef"),
        ModelFile("tiny-id-tokens.txt", 816_730L, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126")
    )

    /**
     * A model is ready only when every file has the pinned size and digest.
     * Length-only checks can incorrectly mark a truncated or modified model as ready.
     */
    fun isInstalled(): Boolean = files.all { spec ->
        File(modelDirectory, spec.name).let { file ->
            file.isFile && file.length() == spec.bytes && runCatching { sha256(file) == spec.sha256 }.getOrDefault(false)
        }
    }

    fun modelDirectoryPath(): String = modelDirectory.absolutePath

    fun install(
        onProgress: (Progress) -> Unit,
        onComplete: (Result<String>) -> Unit
    ) {
        if (closed.get()) {
            onComplete(Result.failure(IllegalStateException("Pemasang model sudah ditutup.")))
            return
        }
        if (!installInProgress.compareAndSet(false, true)) {
            onComplete(Result.failure(IllegalStateException("Unduhan model sedang berlangsung.")))
            return
        }
        try {
            executor.execute {
            try {
                check(!closed.get()) { "Unduhan model dibatalkan." }
                modelDirectory.mkdirs()
                check(modelDirectory.isDirectory && modelDirectory.canWrite()) {
                    "Penyimpanan model tidak dapat diakses."
                }
                val total = files.sumOf { it.bytes }
                val alreadyVerified = files.sumOf { spec ->
                    File(modelDirectory, spec.name)
                        .takeIf { it.isFile && it.length() == spec.bytes && sha256(it) == spec.sha256 }
                        ?.length() ?: 0L
                }
                val requiredSpace = (total - alreadyVerified) + 32L * 1024L * 1024L
                check(modelDirectory.usableSpace >= requiredSpace) {
                    "Ruang penyimpanan tidak cukup. Sediakan sekitar ${(requiredSpace / (1024L * 1024L))} MiB ruang kosong."
                }
                var completed = alreadyVerified
                for (spec in files) {
                    check(!closed.get()) { "Unduhan model dibatalkan." }
                    val destination = File(modelDirectory, spec.name)
                    if (destination.isFile && destination.length() == spec.bytes && sha256(destination) == spec.sha256) continue

                    val temporary = File(modelDirectory, "${spec.name}.download")
                    temporary.delete()
                    val connection = (URL("$BASE_URL/${spec.name}").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        instanceFollowRedirects = true
                        requestMethod = "GET"
                    }
                    activeConnection = connection
                    try {
                        check(!closed.get()) { "Unduhan model dibatalkan." }
                        connection.connect()
                        check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                            "Server model mengembalikan HTTP ${connection.responseCode}"
                        }
                        BufferedInputStream(connection.inputStream).use { input ->
                            FileOutputStream(temporary).use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                var count: Int
                                var fileBytes = 0L
                                while (input.read(buffer).also { count = it } != -1) {
                                    check(!closed.get()) { "Unduhan model dibatalkan." }
                                    output.write(buffer, 0, count)
                                    fileBytes += count
                                    onProgress(Progress(completed + fileBytes, total, spec.name))
                                }
                                output.fd.sync()
                                check(fileBytes == spec.bytes) { "Ukuran ${spec.name} tidak sesuai." }
                            }
                        }
                    } finally {
                        connection.disconnect()
                        if (activeConnection === connection) activeConnection = null
                    }

                    check(!closed.get()) { "Unduhan model dibatalkan." }
                    check(sha256(temporary) == spec.sha256) { "Pemeriksaan SHA-256 ${spec.name} gagal." }
                    if (destination.exists()) check(destination.delete()) { "Tidak bisa mengganti file model lama." }
                    check(temporary.renameTo(destination)) { "Tidak bisa memasang ${spec.name}." }
                    completed += spec.bytes
                }

                check(!closed.get()) { "Unduhan model dibatalkan." }
                check(isInstalled()) { "Pemeriksaan akhir model gagal." }
                onComplete(Result.success(modelDirectory.absolutePath))
            } catch (error: Exception) {
                onComplete(Result.failure(error))
            } finally {
                installInProgress.set(false)
            }
            }
        } catch (error: Exception) {
            installInProgress.set(false)
            onComplete(Result.failure(error))
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var count: Int
            while (input.read(buffer).also { count = it } != -1) digest.update(buffer, 0, count)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        activeConnection?.disconnect()
        executor.shutdownNow()
    }

    companion object {
        private const val BASE_URL = "https://huggingface.co/sankity/sherpa-onnx-whisper-tiny-id/resolve/main"
        const val TOTAL_MODEL_BYTES = 152_943_833L
    }
}
