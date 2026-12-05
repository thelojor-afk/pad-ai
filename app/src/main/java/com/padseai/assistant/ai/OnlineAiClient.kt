package com.padseai.assistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Groq OpenAI-compatible chat client.
 *
 * The API key is encrypted with an Android Keystore AES-GCM key and is never
 * written to source control or logged. Only explicit chat text is sent online.
 */
class OnlineAiClient(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun hasApiKey(): Boolean = preferences.contains(KEY_CIPHERTEXT)

    fun saveApiKey(apiKey: String) {
        require(apiKey.trim().isNotEmpty()) { "API key tidak boleh kosong." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(apiKey.trim().toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        preferences.edit()
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(packed, Base64.NO_WRAP))
            .apply()
    }

    fun clearApiKey() {
        preferences.edit().remove(KEY_CIPHERTEXT).apply()
    }

    suspend fun reply(history: List<ChatMessage>): String = withContext(Dispatchers.IO) {
        val apiKey = readApiKey()
        require(apiKey.isNotBlank()) { "API key AI online belum diatur." }
        require(history.any { it.role == "user" }) { "Tulis pesan terlebih dahulu." }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            history.takeLast(MAX_HISTORY).forEach { turn ->
                val safeContent = turn.content.trim().take(MAX_MESSAGE_CHARS)
                if (safeContent.isNotEmpty() && (turn.role == "user" || turn.role == "assistant")) {
                    put(JSONObject().put("role", turn.role).put("content", safeContent))
                }
            }
        }

        val body = JSONObject()
            .put("model", MODEL_ID)
            .put("messages", messages)
            .put("temperature", 0.7)
            .put("max_completion_tokens", 900)

        val connection = (URL(CHAT_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }

        try {
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val responseStream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = responseStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (status !in 200..299) {
                val detail = runCatching {
                    JSONObject(responseText).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                throw IllegalStateException(
                    when (status) {
                        401, 403 -> "API key ditolak. Periksa kembali kunci Groq."
                        408 -> "Layanan AI terlalu lama merespons. Periksa internet lalu coba lagi."
                        413 -> "Pesan terlalu besar untuk dikirim. Ringkas pesan atau mulai percakapan baru."
                        429 -> "Batas permintaan atau kuota AI tercapai. Tunggu hingga batas gratis pulih; Pad AI tidak akan mengaktifkan layanan berbayar."
                        400 -> "Permintaan tidak diterima penyedia AI: ${detail.ifBlank { "periksa model dan pesan" }}"
                        in 500..599 -> "Server AI sedang bermasalah (HTTP $status). Pesanmu tetap bisa dicoba lagi."
                        else -> "Layanan AI mengembalikan HTTP $status. ${detail.take(180)}"
                    }
                )
            }

            val answer = JSONObject(responseText)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()

            answer.ifBlank { throw IllegalStateException("AI tidak mengirim jawaban. Coba lagi.") }
        } catch (error: SocketTimeoutException) {
            throw IllegalStateException("Koneksi AI terlalu lama. Periksa internet lalu coba lagi.", error)
        } catch (error: UnknownHostException) {
            throw IllegalStateException("Tidak ada koneksi internet atau server AI tidak ditemukan. Pesan belum terkirim.", error)
        } catch (error: java.io.IOException) {
            throw IllegalStateException("Koneksi terputus saat menghubungi AI. Periksa jaringan lalu coba lagi.", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun readApiKey(): String {
        val encoded = preferences.getString(KEY_CIPHERTEXT, null)
            ?: return ""
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > GCM_IV_BYTES) { "Penyimpanan API key rusak. Masukkan ulang API key." }
        val iv = packed.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = packed.copyOfRange(GCM_IV_BYTES, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        const val MODEL_ID = "openai/gpt-oss-20b"
        private const val CHAT_URL = "https://api.groq.com/openai/v1/chat/completions"
        private const val PREFS_NAME = "pad_ai_online_ai"
        private const val KEY_CIPHERTEXT = "groq_api_key_encrypted"
        private const val KEY_ALIAS = "pad_ai_groq_api_key_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val MAX_HISTORY = 20
        private const val MAX_MESSAGE_CHARS = 4_000

        private const val SYSTEM_PROMPT =
            "Kamu adalah Pad AI, asisten pribadi berbahasa Indonesia. " +
            "Jawab dengan ramah, jelas, akurat, dan praktis. Pahami bahasa sehari-hari, " +
            "konteks percakapan, dan pertanyaan lanjutan. Jika tidak yakin, katakan terus terang. " +
            "Jangan mengaku telah melakukan tindakan pada tablet. Saat pengguna meminta tindakan " +
            "perangkat, jelaskan tindakan yang diperlukan; aplikasi akan memeriksa izin dan " +
            "meminta konfirmasi sebelum tindakan sensitif. Jangan meminta atau menampilkan rahasia."
    }
}

data class ChatMessage(
    val role: String,
    val content: String
)
