package com.padseai.assistant.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale
import com.padseai.assistant.voice.OfflineSpeechController

class OnlineChatActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { OnlineChatScreen(onBack = { finish() }) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OnlineChatScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val client = remember { OnlineAiClient(context) }
    val speech = remember { OfflineSpeechController(context.applicationContext) }
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    val conversation = remember { mutableStateListOf<ChatMessage>() }
    var draft by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var configured by remember { mutableStateOf(client.hasApiKey()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var speechStatus by remember { mutableStateOf("Suara diproses offline di tablet.") }
    var listening by remember { mutableStateOf(false) }
    var speakReplies by remember { mutableStateOf(true) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) {
                tts?.let { ttsReady = engineLanguage(it) }
            }
        }
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
            ttsReady = false
        }
    }

    DisposableEffect(speech) {
        onDispose { speech.destroy() }
    }

    MaterialTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Pad AI • Percakapan") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!configured) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Aktifkan AI online gratis", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Pad AI memakai Groq Free dengan model ${OnlineAiClient.MODEL_ID}. Buat API key gratis di console.groq.com/keys, lalu tempel di sini. Jangan aktifkan paket berbayar atau menambahkan metode pembayaran.",
                                fontSize = 13.sp
                            )
                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Groq API key") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                            )
                            Button(
                                onClick = {
                                    runCatching { client.saveApiKey(apiKey) }
                                        .onSuccess {
                                            configured = true
                                            apiKey = ""
                                            error = "Kunci tersimpan terenkripsi di perangkat."
                                        }
                                        .onFailure { error = it.message ?: "Gagal menyimpan API key." }
                                },
                                enabled = apiKey.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("SIMPAN KUNCI DENGAN AMAN") }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("AI online siap", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                        Button(
                            onClick = {
                                if (!busy) {
                                    conversation.clear()
                                    draft = ""
                                    error = "Percakapan baru dimulai."
                                    tts?.stop()
                                }
                            },
                            enabled = !busy
                        ) { Text("CHAT BARU") }
                        Text("Suara", fontSize = 13.sp)
                        Checkbox(checked = speakReplies, onCheckedChange = { speakReplies = it })
                        IconButton(onClick = {
                            client.clearApiKey()
                            configured = false
                            conversation.clear()
                            error = "Kunci API dihapus dari perangkat."
                        }) {
                            Text("Hapus", fontSize = 11.sp)
                        }
                    }
                }

                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (conversation.isEmpty()) {
                        item {
                            Text(
                                "Mulai percakapan. Contoh: “Jelaskan apa itu kecerdasan buatan dengan bahasa sederhana.”",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    }
                    itemsIndexed(conversation) { _, message ->
                        val isUser = message.role == "user"
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = if (isUser) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(if (isUser) "Kamu" else "Pad AI", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.height(4.dp))
                                Text(message.content, fontSize = 14.sp)
                                if (!isUser && speakReplies) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        IconButton(onClick = {
                                            if (ttsReady) tts?.speak(message.content, TextToSpeech.QUEUE_FLUSH, null, "pad_ai_reply")
                                            else error = "Suara Indonesia belum tersedia. Periksa paket Text-to-Speech Android."
                                        }) {
                                            Icon(Icons.Default.VolumeUp, contentDescription = "Bacakan jawaban")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (busy) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator()
                                Text("Pad AI sedang berpikir...")
                            }
                        }
                    }
                }

                Text(speechStatus, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                activity?.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 702)
                                speechStatus = "Izinkan mikrofon, lalu tekan tombol mikrofon sekali lagi."
                            } else {
                                listening = true
                                speech.listen(
                                    onText = { phrase -> activity?.runOnUiThread {
                                        draft = phrase
                                        speechStatus = "Teks suara siap. Periksa lalu tekan KIRIM PESAN."
                                        listening = false
                                    } },
                                    onStatus = { message -> activity?.runOnUiThread {
                                        speechStatus = message
                                        if (message.contains("dihentikan") || message.contains("belum terdengar") ||
                                            message.contains("gagal") || message.contains("belum dipasang") ||
                                            message.contains("belum diberikan")) listening = false
                                    } }
                                )
                            }
                        },
                        enabled = configured && !busy && !listening,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Text(" BICARA")
                    }
                    Button(
                        onClick = { speech.stop(); listening = false; speechStatus = "Mendengarkan dihentikan." },
                        enabled = listening,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Text(" STOP")
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Tulis pesan untuk Pad AI") },
                    maxLines = 4,
                    enabled = configured && !busy
                )
                Button(
                    onClick = {
                        val text = draft.trim()
                        if (text.isNotEmpty() && !busy) {
                            draft = ""
                            error = ""
                            conversation.add(ChatMessage("user", text))
                            busy = true
                            scope.launch {
                                runCatching { client.reply(conversation.toList()) }
                                    .onSuccess { answer ->
                                        conversation.add(ChatMessage("assistant", answer))
                                        if (speakReplies && ttsReady) {
                                            tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "pad_ai_reply")
                                        }
                                    }
                                    .onFailure { failure ->
                                        if (conversation.lastOrNull()?.role == "user" &&
                                            conversation.lastOrNull()?.content == text) {
                                            conversation.removeAt(conversation.lastIndex)
                                        }
                                        draft = text
                                        error = failure.message ?: "Tidak dapat menghubungi AI. Pesan dikembalikan agar bisa dicoba lagi."
                                    }
                                busy = false
                            }
                        }
                    },
                    enabled = configured && draft.isNotBlank() && !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Text(" KIRIM PESAN")
                }
            }
        }
    }
}

private fun engineLanguage(tts: TextToSpeech): Boolean {
    val result = tts.setLanguage(Locale("id", "ID"))
    return result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
}
