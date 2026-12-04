package com.padseai.assistant

import android.Manifest
import android.content.Context
import android.media.AudioManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.padseai.assistant.voice.OfflineSpeechController
import com.padseai.assistant.voice.VoiceCommandParser

private val Ink = Color(0xFF101827)
private val Panel = Color(0xFF19263A)
private val Mint = Color(0xFF67E8C2)
private val Muted = Color(0xFF9AA9BC)

class MainActivity : ComponentActivity() {
    private lateinit var speech: OfflineSpeechController
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speech = OfflineSpeechController(this)
        setContent {
            PadAiScreen(
                onListen = { callback -> listen(callback) },
                onAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                onMicPermission = { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 701) }
            )
        }
    }

    private fun listen(status: (String) -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status("Izinkan mikrofon terlebih dahulu.")
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 701)
            return
        }
        speech.listen({ phrase ->
            val result = VoiceCommandParser.parse(phrase)
            status("Kamu: " + phrase + "\n" + result.message)
            when (result.action) {
                VoiceCommandParser.Action.BACK,
                VoiceCommandParser.Action.HOME,
                VoiceCommandParser.Action.SCROLL_DOWN,
                VoiceCommandParser.Action.SCROLL_UP,
                VoiceCommandParser.Action.RECENTS,
                VoiceCommandParser.Action.NOTIFICATIONS,
                VoiceCommandParser.Action.QUICK_SETTINGS ->
                    sendBroadcast(Intent("com.padseai.assistant.EXECUTE").setPackage(packageName).putExtra("action", result.action.name))
                VoiceCommandParser.Action.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
                VoiceCommandParser.Action.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
                VoiceCommandParser.Action.MUTE -> adjustVolume(AudioManager.ADJUST_MUTE)
                VoiceCommandParser.Action.OPEN_YOUTUBE -> openApp("com.google.android.youtube")
                VoiceCommandParser.Action.OPEN_BROWSER -> openApp("com.android.chrome")
                VoiceCommandParser.Action.OPEN_SETTINGS -> startActivity(Intent(Settings.ACTION_SETTINGS))
                VoiceCommandParser.Action.UNKNOWN -> Unit
            }
        }, status)
    }

    private fun adjustVolume(direction: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun openApp(packageName: String) {
        packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
    }

    override fun onDestroy() {
        speech.destroy()
        super.onDestroy()
    }
}

@Composable
private fun PadAiScreen(
    onListen: ((String) -> Unit) -> Unit,
    onAccessibility: () -> Unit,
    onMicPermission: () -> Unit
) {
    var status by remember { mutableStateOf("Siap menerima perintah") }
    var tab by remember { mutableIntStateOf(0) }
    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Mint, onPrimary = Ink)) {
        Scaffold(containerColor = Ink, bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(tab == 0, { tab = 0 }, icon = { Icon(Icons.Default.Mic, null) }, label = { Text("Asisten") })
                NavigationBarItem(tab == 1, { tab = 1 }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Pengaturan") })
            }
        }) { inset ->
            if (tab == 0) {
                LazyColumn(
                    Modifier.fillMaxSize().padding(inset).padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(top = 28.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("PAD AI", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                                Text("Asisten perangkatmu", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            }
                            Surface(color = Color(0xFF173D3A), shape = RoundedCornerShape(50)) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.WifiOff, null, tint = Mint, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("OFFLINE", color = Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    item {
                        Box(Modifier.fillMaxWidth().height(235.dp)
                            .background(Brush.verticalGradient(listOf(Color(0xFF1D3D4A), Panel)), RoundedCornerShape(30.dp)),
                            contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Box(Modifier.size(112.dp).background(Mint.copy(alpha = 0.13f), CircleShape), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(84.dp).background(Mint.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Mic, null, tint = Mint, modifier = Modifier.size(42.dp))
                                    }
                                }
                                Text("Tekan dan bicara", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                Text("Gunakan bahasa sehari-hari", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                    item {
                        Button(onClick = { onListen { status = it } }, modifier = Modifier.fillMaxWidth().height(58.dp),
                            shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink)) {
                            Icon(Icons.Default.Mic, null)
                            Spacer(Modifier.width(10.dp))
                            Text("MULAI BICARA", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    }
                    item {
                        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("STATUS ASISTEN", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                Text(status, color = Color.White, fontSize = 14.sp)
                            }
                        }
                    }
                    item {
                        Text("COBA UCAPKAN", Modifier.fillMaxWidth(), color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Buka YouTube", "Buka pengaturan", "Kembali", "Ke layar utama", "Scroll ke bawah").forEach {
                                Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text("“" + it + "”", Modifier.padding(14.dp), color = Color.White, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(inset).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item { Text("Pengaturan", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                    item { SettingCard("Kontrol layar", "Izinkan Pad AI memakai Accessibility Android untuk navigasi dan scroll.", "BUKA PENGATURAN AKSESIBILITAS", onAccessibility) }
                    item { SettingCard("Mikrofon", "Pengenalan suara on-device. Tidak menggunakan fallback internet.", "IZINKAN MIKROFON", onMicPermission) }
                    item { Text("Mesin suara offline mandiri akan ditambahkan pada tahap berikutnya.", color = Muted, fontSize = 13.sp) }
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
