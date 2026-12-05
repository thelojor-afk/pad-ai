package com.padseai.assistant

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.padseai.assistant.accessibility.PadAccessibilityService
import com.padseai.assistant.ai.OnlineChatActivity
import com.padseai.assistant.voice.OfflineSpeechController
import com.padseai.assistant.voice.VoiceCommandParser

private val Ink = Color(0xFF101827)
private val Panel = Color(0xFF19263A)
private val Mint = Color(0xFF67E8C2)
private val Muted = Color(0xFF9AA9BC)
private val Warning = Color(0xFFFFC477)

class MainActivity : ComponentActivity() {
    private lateinit var speech: OfflineSpeechController
    private var accessibilityEnabledState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speech = OfflineSpeechController(this)
        accessibilityEnabledState = isPadAccessibilityEnabled()
        setContent {
            PadAiScreen(
                checkOfflineSpeechAvailable = { speech.isOfflineEngineAvailable() },
                accessibilityEnabled = accessibilityEnabledState,
                onListen = { callback -> listen(callback) },
                onStopListening = { speech.stop() },
                onAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                onCheckAccessibility = { isPadAccessibilityEnabled() },
                onOpenOnlineChat = { startActivity(Intent(this, OnlineChatActivity::class.java)) },
                onMicPermission = { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 701) },
                onDownloadModel = { progress, complete ->
                    speech.installModel(
                        onProgress = { percent, file -> runOnUiThread { progress(percent, file) } },
                        onComplete = { result -> runOnUiThread {
                            complete(result.isSuccess, result.exceptionOrNull()?.message ?: "Model Indonesia berhasil dipasang.")
                        } }
                    )
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        accessibilityEnabledState = isPadAccessibilityEnabled()
    }

    private fun isPadAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val target = ComponentName(this, PadAccessibilityService::class.java).flattenToString()
        return enabled.split(':').any { it.equals(target, ignoreCase = true) }
    }

    private fun listen(status: (String) -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            runOnUiThread { status("Izinkan mikrofon terlebih dahulu.") }
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 701)
            return
        }

        speech.listen({ phrase ->
            val result = VoiceCommandParser.parse(phrase)
            runOnUiThread {
                status("Kamu: $phrase\n${result.message}")
                when (result.action) {
                    VoiceCommandParser.Action.BACK,
                    VoiceCommandParser.Action.HOME,
                    VoiceCommandParser.Action.SCROLL_DOWN,
                    VoiceCommandParser.Action.SCROLL_UP,
                    VoiceCommandParser.Action.RECENTS,
                    VoiceCommandParser.Action.NOTIFICATIONS,
                    VoiceCommandParser.Action.QUICK_SETTINGS,
                    VoiceCommandParser.Action.READ_SCREEN -> {
                        if (!isPadAccessibilityEnabled()) {
                            status("Perintah dikenali, tetapi Kontrol Layar belum aktif. Aktifkan Pad AI di Pengaturan Aksesibilitas.")
                        } else {
                            sendBroadcast(Intent("com.padseai.assistant.EXECUTE").setPackage(packageName).putExtra("action", result.action.name))
                        }
                    }
                    VoiceCommandParser.Action.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
                    VoiceCommandParser.Action.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
                    VoiceCommandParser.Action.MUTE -> adjustVolume(AudioManager.ADJUST_MUTE)
                    VoiceCommandParser.Action.UNMUTE -> adjustVolume(AudioManager.ADJUST_UNMUTE)
                    VoiceCommandParser.Action.OPEN_YOUTUBE -> openApp("com.google.android.youtube", "YouTube", status)
                    VoiceCommandParser.Action.OPEN_BROWSER -> openBrowser(status)
                    VoiceCommandParser.Action.OPEN_SETTINGS -> startActivity(Intent(Settings.ACTION_SETTINGS))
                    VoiceCommandParser.Action.UNKNOWN -> Unit
                }
            }
        }, { message -> runOnUiThread { status(message) } })
    }

    private fun adjustVolume(direction: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun openBrowser(status: (String) -> Unit) {
        val intent = packageManager.getLaunchIntentForPackage("com.android.chrome")
            ?: packageManager.getLaunchIntentForPackage("com.google.android.chrome")
        if (intent == null) status("Browser Chrome tidak ditemukan di perangkat.")
        else startActivity(intent)
    }

    private fun openApp(packageName: String, label: String, status: (String) -> Unit) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch == null) status("Aplikasi $label tidak ditemukan.")
        else startActivity(launch)
    }

    override fun onDestroy() {
        speech.destroy()
        super.onDestroy()
    }
}

@Composable
private fun PadAiScreen(
    checkOfflineSpeechAvailable: () -> Boolean,
    accessibilityEnabled: Boolean,
    onListen: ((String) -> Unit) -> Unit,
    onStopListening: () -> Unit,
    onAccessibility: () -> Unit,
    onCheckAccessibility: () -> Boolean,
    onOpenOnlineChat: () -> Unit,
    onMicPermission: () -> Unit,
    onDownloadModel: ((Int, String) -> Unit, (Boolean, String) -> Unit) -> Unit
) {
    var status by remember { mutableStateOf("Siap menerima perintah") }
    var listening by remember { mutableStateOf(false) }
    var accessEnabled by remember { mutableStateOf(accessibilityEnabled) }
    LaunchedEffect(accessibilityEnabled) { accessEnabled = accessibilityEnabled }
    var tab by remember { mutableIntStateOf(0) }
    var modelReady by remember { mutableStateOf(false) }
    var modelChecking by remember { mutableStateOf(true) }
    var downloadBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        modelReady = runCatching {
            withContext(Dispatchers.IO) { checkOfflineSpeechAvailable() }
        }.getOrDefault(false)
        modelChecking = false
    }
    var downloadPercent by remember { mutableIntStateOf(0) }
    var downloadStatus by remember { mutableStateOf("") }

    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Mint, onPrimary = Ink)) {
        Scaffold(containerColor = Ink, bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Mic, null) }, label = { Text("Asisten") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Pengaturan") })
            }
        }) { inset ->
            if (tab == 0) {
                LazyColumn(
                    Modifier.fillMaxSize().padding(inset).padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(top = 26.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("PAD AI", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                                Text("Asisten perangkatmu", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                Text("Kontrol tablet dengan suara", color = Muted, fontSize = 13.sp)
                            }
                            Surface(color = if (modelReady) Color(0xFF173D3A) else Color(0xFF49351F), shape = RoundedCornerShape(50)) {
                                Row(Modifier.padding(horizontal = 11.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.WifiOff, null, tint = if (modelReady) Mint else Warning, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (modelReady) "SIAP OFFLINE" else "SETUP MODEL", color = if (modelReady) Mint else Warning, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    item {
                        Box(
                            Modifier.fillMaxWidth().height(218.dp)
                                .background(Brush.verticalGradient(listOf(Color(0xFF1D3D4A), Panel)), RoundedCornerShape(30.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(108.dp).background(Mint.copy(alpha = 0.13f), CircleShape), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(82.dp).background(Mint.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Mic, null, tint = Mint, modifier = Modifier.size(40.dp))
                                    }
                                }
                                Text(if (listening) "Pad AI sedang mendengarkan" else "Tekan dan bicara", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                                Text("Gunakan bahasa sehari-hari", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                if (listening) {
                                    onStopListening()
                                    listening = false
                                    status = "Mendengarkan dihentikan."
                                } else {
                                    listening = true
                                    onListen {
                                        status = it
                                        listening = it.startsWith("Menyiapkan mesin suara") ||
                                            it.startsWith("Mendengarkan") || it.startsWith("Suara terdeteksi") ||
                                            it.startsWith("Memproses suara")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(58.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (listening) Color(0xFFFFB86B) else Mint,
                                contentColor = Ink
                            )
                        ) {
                            Icon(Icons.Default.Mic, null)
                            Spacer(Modifier.width(10.dp))
                            Text(if (listening) "HENTIKAN MIKROFON" else "MULAI BICARA", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    }
                    item {
                        Button(
                            onClick = onOpenOnlineChat,
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("BUKA PERCAKAPAN AI ONLINE", fontWeight = FontWeight.Bold)
                        }
                    }
                    item {
                        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("STATUS ASISTEN", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                Text(status, color = Color.White, fontSize = 14.sp)
                                Divider(color = Color(0xFF34445B))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(color = if (accessEnabled) Color(0xFF17483E) else Color(0xFF49351F), shape = CircleShape) {
                                        Box(Modifier.size(8.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (accessEnabled) "Kontrol layar aktif" else "Kontrol layar belum diaktifkan", color = if (accessEnabled) Mint else Warning, fontSize = 12.sp)
                                }
                                if (modelChecking) {
                                    Text("Sedang memeriksa model suara di penyimpanan...", color = Muted, fontSize = 12.sp)
                                } else if (!modelReady) {
                                    Text("Model suara Indonesia belum dipasang. Buka Pengaturan untuk mengunduhnya satu kali.", color = Warning, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    item {
                        Text("CONTOH PERINTAH", Modifier.fillMaxWidth(), color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "Buka YouTube", "Buka pengaturan", "Kembali", "Ke layar utama",
                                "Tampilkan aplikasi terakhir", "Buka notifikasi", "Buka pengaturan cepat",
                                "Gulir ke bawah", "Bacakan layar", "Besarkan volume", "Senyapkan", "Bunyikan"
                            ).forEach { phrase ->
                                Surface(color = Panel, shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text("“$phrase”", Modifier.padding(horizontal = 14.dp, vertical = 12.dp), color = Color.White, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(inset).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item { Text("Pengaturan", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                    item {
                        SettingCard(
                            title = "Kontrol layar",
                            description = if (accessEnabled) "Pad AI sudah diizinkan mengontrol navigasi dan scroll." else "Aktifkan layanan aksesibilitas agar Pad AI dapat mengontrol navigasi dan scroll.",
                            action = if (accessEnabled) "BUKA PENGATURAN AKSESIBILITAS" else "AKTIFKAN KONTROL LAYAR",
                            onClick = onAccessibility
                        )
                    }
                    item {
                        OutlinedButton(onClick = { accessEnabled = onCheckAccessibility() }, modifier = Modifier.fillMaxWidth()) {
                            Text("PERIKSA STATUS AKSESIBILITAS", color = Mint)
                        }
                    }
                    item {
                        SettingCard(
                            title = "Mikrofon",
                            description = "Mikrofon diproses langsung di tablet. Audio tidak dikirim ke server.",
                            action = "IZINKAN MIKROFON",
                            onClick = onMicPermission
                        )
                    }
                    item {
                        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Mesin suara Indonesia", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text(
                                    if (modelReady) "Whisper Tiny Indonesia sudah terpasang. Pengenalan ucapan berjalan lokal tanpa internet."
                                    else "Whisper Tiny Indonesia • unduhan sekitar 146 MB. Internet hanya digunakan untuk mengunduh model, bukan saat mengenali suara.",
                                    color = Muted, fontSize = 13.sp
                                )
                                if (downloadBusy) {
                                    LinearProgressIndicator(progress = { downloadPercent / 100f }, modifier = Modifier.fillMaxWidth())
                                    Text("Mengunduh $downloadPercent% • $downloadStatus", color = Mint, fontSize = 12.sp)
                                } else if (downloadStatus.isNotBlank()) {
                                    Text(downloadStatus, color = if (modelReady) Mint else Warning, fontSize = 12.sp)
                                }
                                Button(
                                    enabled = !downloadBusy && !modelReady && !modelChecking,
                                    onClick = {
                                        downloadBusy = true
                                        downloadPercent = 0
                                        downloadStatus = "Menyiapkan unduhan..."
                                        onDownloadModel(
                                            { percent, file ->
                                                downloadPercent = percent
                                                downloadStatus = file
                                            },
                                            { success, message ->
                                                downloadBusy = false
                                                modelReady = success
                                                downloadPercent = if (success) 100 else downloadPercent
                                                downloadStatus = message
                                            }
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (modelChecking) "MEMERIKSA MODEL..." else if (modelReady) "MODEL SUDAH TERPASANG" else if (downloadBusy) "SEDANG MENGUNDUH..." else "UNDUH MODEL SUARA")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingCard(title: String, description: String, action: String, onClick: () -> Unit) {
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(description, color = Muted, fontSize = 13.sp)
            OutlinedButton(onClick = onClick) { Text(action, color = Mint) }
        }
    }
}
