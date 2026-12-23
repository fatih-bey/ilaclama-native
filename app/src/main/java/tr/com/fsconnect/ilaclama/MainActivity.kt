package tr.com.fsconnect.ilaclama

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

class MainActivity : ComponentActivity() {
    private lateinit var voiceEngine: VoiceEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        voiceEngine = VoiceEngine(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SahaAnaEkrani(voiceEngine)
            }
        }
    }

    override fun onDestroy() {
        voiceEngine.kapat()
        super.onDestroy()
    }
}

@SuppressLint("MissingPermission")
@Composable
fun SahaAnaEkrani(voiceEngine: VoiceEngine) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var durumMesaji by remember { mutableStateOf("Hazır — Konum ve mikrofon izni kontrol ediliyor") }
    var dinliyor by remember { mutableStateOf(false) }
    var cizimModu by remember { mutableStateOf(false) }
    var gezinmeModu by remember { mutableStateOf(true) }
    var seciliPafta by remember { mutableStateOf<Int?>(null) }
    val sokaklar = remember {
        mutableStateListOf(
            SokakKaydi("1", "Yavuz Selim 1. Sokak", 1, LatLng(37.5862, 36.9355)),
            SokakKaydi("2", "Yavuz Selim 4. Sokak", 1, LatLng(37.5854, 36.9368)),
            SokakKaydi("3", "Şehit Ömer Halisdemir Cad.", 2, LatLng(37.5841, 36.9382)),
            SokakKaydi("4", "Yavuz Selim 12. Sokak", 2, LatLng(37.5835, 36.9395)),
            SokakKaydi("5", "Aksu Çevreyolu Yan Sok.", 3, LatLng(37.5822, 36.9410))
        )
    }

    val izinIstek = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { sonuc ->
        val konumOk = sonuc[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val micOk = sonuc[Manifest.permission.RECORD_AUDIO] == true
        durumMesaji = "Konum: ${if (konumOk) "OK" else "Yok"} | Mikrofon: ${if (micOk) "OK" else "Yok"}"
    }

    LaunchedEffect(Unit) {
        izinIstek.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.RECORD_AUDIO
            )
        )
    }

    fun konumaGit() {
        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!ok) {
            durumMesaji = "Önce konum izni verin"
            return
        }
        val fused = LocationServices.getFusedLocationProviderClient(context)
        fused.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), 16.5))
                durumMesaji = "Konum ortalandı (${String.format("%.4f", loc.latitude)}, ${String.format("%.4f", loc.longitude)})"
            } else {
                // Kahramanmaras merkez
                mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(37.5847, 36.9371), 13.5))
                durumMesaji = "GPS bekleniyor, Kahramanmaraş merkeze gidildi"
            }
        }
    }

    fun mikrofonBaslat() {
        val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!micOk) {
            durumMesaji = "Mikrofon izni verilmedi"
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            durumMesaji = "Bu cihazda ses tanıma servisi bulunamadı"
            return
        }
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                dinliyor = true
                durumMesaji = "Dinliyorum... Konuşabilirsiniz"
            }
            override fun onResults(results: Bundle?) {
                dinliyor = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) {
                    durumMesaji = "Algılandı: $text"
                    scope.launch {
                        val sonuc = AiAsistan.akilliCozumle(text)
                        val cevap = if (sonuc.aksiyon == "bol_ve_baslat") {
                            "${sonuc.mahalle ?: "Bölge"} ${sonuc.paftaSayisi ?: 2} paftaya bölünüyor"
                        } else {
                            "${sonuc.mahalle ?: text} için rota hazırlanıyor"
                        }
                        durumMesaji = "[${sonuc.kaynak}] $cevap"
                        voiceEngine.konus(cevap) { d -> durumMesaji = d }
                    }
                }
                sr.destroy()
            }
            override fun onError(error: Int) {
                dinliyor = false
                durumMesaji = "Mikrofon hata kodu: $error"
                sr.destroy()
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { dinliyor = false }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
        }
        sr.startListening(intent)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    onCreate(null)
                    getMapAsync { map ->
                        mapRef = map
                        map.setStyle(Style.Builder().fromJson("""{"version":8,"sources":{"osm":{"type":"raster","tiles":["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],"tileSize":256,"attribution":"© OpenStreetMap"}},"layers":[{"id":"osm","type":"raster","source":"osm"}]}""")) {
                            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(37.5847, 36.9371), 13.0))
                        }
                    }
                }
            }
        )

        // Üst durum çubuğu (SYNC 4 için büyük, net)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .background(Color(0xDD111827), RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = durumMesaji, color = Color.White, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    scope.launch {
                        voiceEngine.konus("Günaydın Fatih... Sistemler hazır, GPS bağlantısı aktif. Yavuz Selim Mahallesi üç paftaya bölündü... Şu an birinci paftanın girişine rota çiziliyor. İyi görevler.") { d -> durumMesaji = d }
                    }
                }
            ) {
                Icon(Icons.Default.VolumeUp, contentDescription = "Ses Test")
                Spacer(Modifier.width(6.dp))
                Text("Ses Test")
            }
        }

        // Sağ alt kontrol düğmeleri: Konumum + Mikrofon + Kendim Çiz
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.End
        ) {
            if (cizimModu) {
                ExtendedFloatingActionButton(
                    onClick = { gezinmeModu = !gezinmeModu },
                    containerColor = if (gezinmeModu) Color(0xFF0284C7) else Color(0xFFD97706),
                    icon = { Icon(if (gezinmeModu) Icons.Default.PanTool else Icons.Default.Edit, null) },
                    text = { Text(if (gezinmeModu) "Gezin" else "Çiz") }
                )
            }
            FloatingActionButton(
                onClick = {
                    cizimModu = !cizimModu
                    if (cizimModu) gezinmeModu = true
                },
                containerColor = if (cizimModu) Color(0xFFD97706) else Color(0xFF334155)
            ) {
                Icon(Icons.Default.Polyline, contentDescription = "Kendim Çiz", tint = Color.White)
            }
            FloatingActionButton(
                onClick = { mikrofonBaslat() },
                containerColor = if (dinliyor) Color(0xFFDC2626) else Color(0xFF16A34A)
            ) {
                Icon(Icons.Default.Mic, contentDescription = "Sesli Komut", tint = Color.White)
            }
            FloatingActionButton(
                onClick = { konumaGit() },
                containerColor = Color(0xFF2563EB)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Konumum", tint = Color.White)
            }
        }

        SokakTakipPaneli(
            sokaklar = sokaklar.toList(),
            seciliPafta = seciliPafta,
            onPaftaSec = { seciliPafta = it },
            onDurumDegistir = { id ->
                val idx = sokaklar.indexOfFirst { it.id == id }
                if (idx != -1) {
                    val eski = sokaklar[idx]
                    sokaklar[idx] = eski.copy(tamamlandi = !eski.tamamlandi)
                }
            },
            onSokagaGit = { sokak ->
                mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(sokak.konum, 17.0))
                durumMesaji = "${sokak.ad} odaklandı (Pafta ${sokak.paftaNo})"
            },
            onSesliOzet = { mesaj ->
                durumMesaji = mesaj
                scope.launch { voiceEngine.konus(mesaj) { d -> durumMesaji = d } }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
