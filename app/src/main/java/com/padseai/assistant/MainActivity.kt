package com.padseai.assistant

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import android.os.Bundle
import android.provider.Settings
import android.provider.AlarmClock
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
                    VoiceCommandParser.Action.SET_VOLUME -> setMediaVolume(result.targetValue ?: 0, status)
                    VoiceCommandParser.Action.CALCULATE -> status(OfflineCalculator.evaluate(result.targetName.orEmpty()))
                    VoiceCommandParser.Action.TRANSLATE -> status(OfflineDictionary.lookup(result.targetName.orEmpty()))
                    VoiceCommandParser.Action.ASK_KNOWLEDGE -> status(OfflineKnowledge.answer(result.targetName.orEmpty()))
                    VoiceCommandParser.Action.CONVERT_UNITS -> status(OfflineCalculator.convert(result.targetName.orEmpty()))
                    VoiceCommandParser.Action.SAVE_NOTE -> saveOfflineNote(result.targetName.orEmpty(), status)
                    VoiceCommandParser.Action.SHOW_NOTES -> showOfflineNotes(status)
                    VoiceCommandParser.Action.SET_TIMER -> setDeviceTimer(result.targetValue ?: 0, status)
                    VoiceCommandParser.Action.SET_ALARM -> setDeviceAlarm(result.targetValue ?: -1, status)
                    VoiceCommandParser.Action.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
                    VoiceCommandParser.Action.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
                    VoiceCommandParser.Action.MUTE -> adjustVolume(AudioManager.ADJUST_MUTE)
                    VoiceCommandParser.Action.UNMUTE -> adjustVolume(AudioManager.ADJUST_UNMUTE)
                    VoiceCommandParser.Action.OPEN_YOUTUBE -> openApp("com.google.android.youtube", "YouTube", status)
                    VoiceCommandParser.Action.OPEN_BROWSER -> openBrowser(status)
                    VoiceCommandParser.Action.OPEN_SETTINGS -> startActivity(Intent(Settings.ACTION_SETTINGS))
                    VoiceCommandParser.Action.OPEN_CAMERA -> openFirstAvailable(
                        listOf("com.android.camera2", "com.google.android.GoogleCamera", "org.lineageos.snap", "com.miui.camera"),
                        "Kamera", status
                    )
                    VoiceCommandParser.Action.OPEN_GALLERY -> openFirstAvailable(
                        listOf("com.google.android.apps.photos", "com.miui.gallery", "com.android.gallery3d", "com.google.android.gallery3d"),
                        "Galeri", status
                    )
                    VoiceCommandParser.Action.OPEN_CALCULATOR -> openFirstAvailable(
                        listOf("com.google.android.calculator", "com.miui.calculator", "com.android.calculator2"),
                        "Kalkulator", status
                    )
                    VoiceCommandParser.Action.OPEN_MAPS -> openFirstAvailable(
                        listOf("com.google.android.apps.maps"), "Google Maps", status
                    )
                    VoiceCommandParser.Action.OPEN_WHATSAPP -> openFirstAvailable(
                        listOf("com.whatsapp"), "WhatsApp", status
                    )
                    VoiceCommandParser.Action.OPEN_FILES -> openFirstAvailable(
                        listOf("com.google.android.documentsui", "com.mi.android.globalFileexplorer", "com.android.documentsui"),
                        "Pengelola file", status
                    )
                    VoiceCommandParser.Action.OPEN_CLOCK -> openFirstAvailable(
                        listOf("com.google.android.deskclock", "com.android.deskclock", "com.miui.clock"),
                        "Jam", status
                    )
                    VoiceCommandParser.Action.WIFI_SETTINGS -> openSystemSettings(Settings.ACTION_WIFI_SETTINGS, status)
                    VoiceCommandParser.Action.BLUETOOTH_SETTINGS -> openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS, status)
                    VoiceCommandParser.Action.DISPLAY_SETTINGS -> openSystemSettings(Settings.ACTION_DISPLAY_SETTINGS, status)
                    VoiceCommandParser.Action.SOUND_SETTINGS -> openSystemSettings(Settings.ACTION_SOUND_SETTINGS, status)
                    VoiceCommandParser.Action.BATTERY_STATUS -> status(readBatteryStatus())
                    VoiceCommandParser.Action.SHOW_TIME -> status("Waktu perangkat: " + SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date()))
                    VoiceCommandParser.Action.SHOW_DATE -> status("Tanggal perangkat: " + SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("id", "ID")).format(Date()))
                    VoiceCommandParser.Action.SHOW_HELP -> status(offlineHelpText())
                    VoiceCommandParser.Action.LIST_APPS -> status(listInstalledApps())
                    VoiceCommandParser.Action.OPEN_APP -> openInstalledApp(result.targetName.orEmpty(), status)
                    VoiceCommandParser.Action.UNKNOWN -> Unit
                }
            }
        }, { message -> runOnUiThread { status(message) } })
    }

    private fun setDeviceTimer(seconds: Int, status: (String) -> Unit) {
        if (seconds !in 1..604800) {
            status("Durasi timer tidak valid.")
            return
        }
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Timer Pad AI")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        runCatching {
            if (intent.resolveActivity(packageManager) == null) {
                status("Aplikasi jam dengan fitur timer tidak ditemukan.")
            } else {
                startActivity(intent)
                status("Timer disiapkan. Periksa lalu konfirmasi di aplikasi Jam.")
            }
        }.onFailure { status("Tidak dapat membuka timer: ${it.message ?: "kesalahan perangkat"}.") }
    }

    private fun setDeviceAlarm(minutesAfterMidnight: Int, status: (String) -> Unit) {
        if (minutesAfterMidnight !in 0 until 1440) {
            status("Waktu alarm tidak valid.")
            return
        }
        val hour = minutesAfterMidnight / 60
        val minute = minutesAfterMidnight % 60
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Alarm Pad AI")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        runCatching {
            if (intent.resolveActivity(packageManager) == null) {
                status("Aplikasi jam dengan fitur alarm tidak ditemukan.")
            } else {
                startActivity(intent)
                status("Alarm disiapkan. Periksa lalu konfirmasi di aplikasi Jam.")
            }
        }.onFailure { status("Tidak dapat membuka alarm: ${it.message ?: "kesalahan perangkat"}.") }
    }
    private fun saveOfflineNote(note: String, status: (String) -> Unit) {
        val clean = note.trim().take(2000)
        if (clean.isBlank()) {
            status("Isi catatan kosong. Ucapkan: catat lalu isi catatan.")
            return
        }
        val prefs = getSharedPreferences("pad_ai_local_notes", MODE_PRIVATE)
        val notes = runCatching { JSONArray(prefs.getString("notes", "[]")) }.getOrElse { JSONArray() }
        notes.put(JSONObject().put("text", clean).put("createdAt", System.currentTimeMillis()))
        while (notes.length() > 100) notes.remove(0)
        prefs.edit().putString("notes", notes.toString()).apply()
        status("Catatan tersimpan secara offline. Total catatan: ${notes.length()}.")
    }

    private fun showOfflineNotes(status: (String) -> Unit) {
        val prefs = getSharedPreferences("pad_ai_local_notes", MODE_PRIVATE)
        val notes = runCatching { JSONArray(prefs.getString("notes", "[]")) }.getOrElse { JSONArray() }
        if (notes.length() == 0) {
            status("Belum ada catatan. Ucapkan: catat lalu isi catatan.")
            return
        }
        val start = maxOf(0, notes.length() - 10)
        val output = (start until notes.length()).mapNotNull { index ->
            val item = notes.optJSONObject(index) ?: return@mapNotNull null
            val stamp = item.optLong("createdAt", 0L)
            val date = if (stamp > 0L) SimpleDateFormat("dd/MM HH:mm", Locale("id", "ID")).format(Date(stamp)) else ""
            "${index + 1}. [$date] ${item.optString("text")}"
        }
        status("Catatan tersimpan (terbaru maksimal 10):\n" + output.joinToString("\n"))
    }

    private fun openFirstAvailable(packages: List<String>, label: String, status: (String) -> Unit) {
        for (packageId in packages) {
            val launch = packageManager.getLaunchIntentForPackage(packageId)
            if (launch != null) {
                startActivity(launch)
                return
            }
        }
        status("Aplikasi $label tidak ditemukan. Pastikan aplikasi sudah terpasang.")
    }

    private fun openSystemSettings(action: String, status: (String) -> Unit) {
        runCatching { startActivity(Intent(action)) }
            .onFailure { status("Pengaturan tersebut tidak tersedia pada perangkat ini.") }
    }

    private fun readBatteryStatus(): String {
        val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return "Informasi baterai tidak tersedia."
        val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val temperature = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
        if (percent < 0) return "Persentase baterai tidak dapat dibaca."
        val charging = if (plugged) "sedang diisi" else "tidak sedang diisi"
        val tempText = if (temperature >= 0) ", suhu sekitar ${temperature / 10.0}°C" else ""
        return "Baterai tersisa $percent persen, $charging$tempText."
    }


    private fun openInstalledApp(spokenName: String, status: (String) -> Unit) {
        val query = normalizeAppName(spokenName)
        if (query.isBlank()) {
            status("Sebutkan nama aplikasi yang ingin dibuka.")
            return
        }
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = packageManager.queryIntentActivities(launcherIntent, 0).mapNotNull { info ->
            val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
            if (label.isBlank()) null else Triple(label, normalizeAppName(label), info.activityInfo.packageName)
        }
        val exact = matches.filter { it.second == query }
        val candidates = if (exact.isNotEmpty()) exact else matches.filter { it.second.contains(query) || query.contains(it.second) }
        val distinctPackages = candidates.distinctBy { it.third }
        if (distinctPackages.size != 1) {
            val names = distinctPackages.take(5).joinToString(", ") { it.first }
            status(if (distinctPackages.isEmpty()) "Aplikasi '$spokenName' tidak ditemukan. Ucapkan 'daftar aplikasi' untuk melihat pilihan."
                else "Nama '$spokenName' cocok dengan beberapa aplikasi: $names. Sebutkan nama yang lebih lengkap.")
            return
        }
        val selected = distinctPackages.first()
        val launch = packageManager.getLaunchIntentForPackage(selected.third)
        if (launch == null) status("Aplikasi ${selected.first} tidak memiliki halaman pembuka.")
        else runCatching { startActivity(launch) }.onFailure { status("Tidak dapat membuka ${selected.first}.") }
    }

    private fun listInstalledApps(): String {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val names = packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { it.loadLabel(packageManager)?.toString()?.trim() }
            .filter { it.isNotBlank() }.distinct()
            .sortedBy { it.lowercase(Locale("id", "ID")) }
        if (names.isEmpty()) return "Tidak menemukan aplikasi yang dapat dibuka."
        val shown = names.take(35)
        val suffix = if (names.size > shown.size) ". Dan ${names.size - shown.size} aplikasi lainnya." else "."
        return "Aplikasi yang dapat dibuka: ${shown.joinToString(", ")}$suffix"
    }

    private fun normalizeAppName(value: String): String =
        java.text.Normalizer.normalize(value.lowercase(Locale("id", "ID")), java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun offlineHelpText(): String =
        "Kemampuan offline Pad AI: navigasi kembali dan beranda, aplikasi terbaru, notifikasi, pengaturan cepat, gulir layar, baca teks layar, kontrol volume termasuk pengaturan persentase, menyimpan dan membaca catatan lokal, memasang timer dan alarm melalui aplikasi Jam setelah konfirmasi pengguna, menghitung operasi matematika dasar termasuk persentase, serta mengonversi satuan panjang, massa, volume, waktu, data, serta suhu dengan perintah suara, menerjemahkan kata dan frasa umum Indonesia-Inggris secara offline, menjawab pertanyaan pelajaran dasar dari ringkasan pengetahuan lokal, membuka aplikasi berdasarkan nama, menyebutkan daftar aplikasi, serta membuka YouTube, browser, kamera, galeri, kalkulator, peta, WhatsApp, file, dan jam. Pad AI juga dapat membuka pengaturan Wi-Fi, Bluetooth, tampilan, suara, memeriksa baterai, serta memberi tahu waktu dan tanggal. Ucapkan perintah dengan jelas."

    private fun setMediaVolume(percent: Int, status: (String) -> Unit) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) {
            status("Kontrol volume media tidak tersedia.")
            return
        }
        val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        val actual = (target * 100f / max).toInt()
        status("Volume media diatur sekitar $actual persen.")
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
                                "Gulir ke bawah", "Bacakan layar", "Besarkan volume", "Senyapkan", "Bunyikan",
                                "Buka kamera", "Buka galeri", "Buka kalkulator", "Buka WhatsApp",
                                "Buka Google Maps", "Buka pengelola file", "Buka alarm", "Atur alarm jam 6 pagi", "Alarm pukul 18:30",
                                "Pengaturan Wi-Fi", "Pengaturan Bluetooth", "Pengaturan layar",
                                "Cek baterai", "Sekarang jam berapa", "Hari ini tanggal berapa", "Bantuan"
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
