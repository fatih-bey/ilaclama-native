package tr.com.fsconnect.ilaclama

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.ExperimentalComposeUiApi
import android.view.MotionEvent
import android.graphics.PointF
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import com.google.android.gms.location.Priority
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationCallback
import android.os.Looper
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.expressions.Expression
import java.net.URI

private fun bayrakBitmap(): android.graphics.Bitmap {
    val sz = 128
    val bmp = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    // Bayrak diregi
    val polePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; strokeWidth = 10f; strokeCap = android.graphics.Paint.Cap.ROUND
    }
    c.drawLine(36f, 20f, 36f, sz - 18f, polePaint)
    // Kirmizi bayrak ucgeni
    val flagPath = android.graphics.Path().apply {
        moveTo(36f, 22f); lineTo(106f, 44f); lineTo(36f, 68f); close()
    }
    val flagPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#EF4444"); style = android.graphics.Paint.Style.FILL
    }
    c.drawPath(flagPath, flagPaint)
    val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; style = android.graphics.Paint.Style.STROKE; strokeWidth = 4f
    }
    c.drawPath(flagPath, borderPaint)
    return bmp
}

private fun aracOkBitmap(): android.graphics.Bitmap {
    val sz = 192
    val bmp = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val cx = sz / 2f

    val arrowPath = android.graphics.Path().apply {
        moveTo(cx, 12f); lineTo(sz - 26f, sz - 26f); lineTo(cx, sz - 62f); lineTo(26f, sz - 26f); close()
    }
    val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0284C7"); style = android.graphics.Paint.Style.FILL
    }
    c.drawPath(arrowPath, fillPaint)

    val leftHighlight = android.graphics.Path().apply {
        moveTo(cx, 12f); lineTo(cx, sz - 62f); lineTo(26f, sz - 26f); close()
    }
    val leftPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#38BDF8"); style = android.graphics.Paint.Style.FILL
    }
    c.drawPath(leftHighlight, leftPaint)

    val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; style = android.graphics.Paint.Style.STROKE
        strokeWidth = 9f; strokeJoin = android.graphics.Paint.Join.ROUND
    }
    c.drawPath(arrowPath, borderPaint)
    return bmp
}

class MainActivity : ComponentActivity() {
    private lateinit var voiceEngine: VoiceEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        voiceEngine = VoiceEngine(this)

        setContent {
            AutoUpdateDialog(context = this@MainActivity)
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

private fun polygonGeoJson(noktalar: List<LatLng>): String {
    if (noktalar.size < 2) return """{"type":"FeatureCollection","features":[]}"""
    val coords = noktalar.toMutableList()
    if (coords.size >= 3 && coords.first() != coords.last()) {
        coords.add(coords.first())
    }
    val type = if (coords.size >= 4) "Polygon" else "LineString"
    val coordStr = coords.joinToString(",") { "[${it.longitude},${it.latitude}]" }
    val geom = if (type == "Polygon") """{"type":"Polygon","coordinates":[[$coordStr]]}"""
    else """{"type":"LineString","coordinates":[$coordStr]}"""
    return """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":$geom,"properties":{}}]}"""
}

@SuppressLint("MissingPermission")
@Composable
fun SahaAnaEkrani(voiceEngine: VoiceEngine) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleRef by remember { mutableStateOf<Style?>(null) }
    var mahalleDialogAcik by remember { mutableStateOf(false) }
    val tumMahalleler = remember { MahalleRepo.yukle(context) }
    var durumMesaji by remember { mutableStateOf("Hazır — Konum ve mikrofon izni kontrol ediliyor") }
    var dinliyor by remember { mutableStateOf(false) }
    var cizimModu by remember { mutableStateOf(false) }
    var gezinmeModu by remember { mutableStateOf(true) }
    var sesMenuAcik by remember { mutableStateOf(false) }
    var seciliSes by remember { mutableStateOf(voiceEngine.aktifSes) }
    var geceModu by remember { mutableStateOf(true) }

    fun haritaStilUri(geceModu: Boolean): String {
    val tileUrl = if (geceModu) {
        "https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}"
    } else {
        "https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}"
    }
    val styleJson = """{
      "version": 8,
      "sources": {
        "g-tiles": {
          "type": "raster",
          "tiles": ["$tileUrl"],
          "tileSize": 256,
          "maxzoom": 20
        }
      },
      "layers": [
        {"id": "g-layer", "type": "raster", "source": "g-tiles"}
      ]
    }""".trimIndent()
    val f = java.io.File(java.lang.System.getProperty("java.io.tmpdir"), if (geceModu) "google_uydu.json" else "google_normal.json")
    f.writeText(styleJson)
    return android.net.Uri.fromFile(f).toString()
}
    var mevcutKonum by remember { mutableStateOf(LatLng(37.5847, 36.9371)) }
    var aracBearing by remember { mutableStateOf(0.0) }
    var surusModu by remember { mutableStateOf(false) }

    val cizimNoktalari = remember { mutableStateListOf<LatLng>() }
    val izNoktalari = remember { mutableStateListOf<LatLng>() }
    var paftalar by remember { mutableStateOf<List<List<LatLng>>>(emptyList()) }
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

    val paftaRenkleri = listOf("#3B82F6", "#22C55E", "#F59E0B", "#A855F7")

    fun katmanlariKur(style: Style) {
        if (style.getSource("arac-iz-source") == null) {
            style.addSource(org.maplibre.android.style.sources.GeoJsonSource("arac-iz-source"))
            style.addLayer(
                org.maplibre.android.style.layers.LineLayer("arac-iz-layer", "arac-iz-source").withProperties(
                    org.maplibre.android.style.layers.PropertyFactory.lineColor(android.graphics.Color.parseColor("#22C55E")),
                    org.maplibre.android.style.layers.PropertyFactory.lineWidth(5.5f),
                    org.maplibre.android.style.layers.PropertyFactory.lineOpacity(0.9f)
                )
            )
        }

        styleRef = style
        if (style.getSource("mahalle-src") == null) {
            style.addSource(GeoJsonSource("mahalle-src", URI("asset://dulkadiroglu_mahalleler.geojson")))
            style.addLayer(
                FillLayer("mahalle-fill", "mahalle-src").withProperties(
                    fillColor(
                        Expression.match(
                            Expression.get("TUR"),
                            Expression.literal("MERKEZ"), Expression.color(AndroidColor.parseColor("#3B82F6")),
                            Expression.literal("KIRSAL"), Expression.color(AndroidColor.parseColor("#22C55E")),
                            Expression.color(AndroidColor.parseColor("#94A3B8"))
                        )
                    ),
                    fillOpacity(0.10f)
                )
            )
            style.addLayer(
                LineLayer("mahalle-line", "mahalle-src").withProperties(
                    lineColor(
                        Expression.match(
                            Expression.get("TUR"),
                            Expression.literal("MERKEZ"), Expression.color(AndroidColor.parseColor("#2563EB")),
                            Expression.literal("KIRSAL"), Expression.color(AndroidColor.parseColor("#16A34A")),
                            Expression.color(AndroidColor.parseColor("#64748B"))
                        )
                    ),
                    lineWidth(1.5f)
                )
            )
        }
        val merkezRenkPaleti = listOf(
            "#EF4444", "#F97316", "#F59E0B", "#EAB308", "#84CC16",
            "#22C55E", "#10B981", "#14B8A6", "#06B6D4", "#0EA5E9",
            "#3B82F6", "#6366F1", "#8B5CF6", "#A855F7", "#D946EF",
            "#EC4899", "#F43F5E"
        )
        val merkezFeatures = tumMahalleler
            .filter { it.tur.equals("MERKEZ", ignoreCase = true) && it.poligonlar.isNotEmpty() }
            .mapIndexed { idx, mah ->
                val renk = merkezRenkPaleti[idx % merkezRenkPaleti.size]
                val poly = mah.poligonlar.maxByOrNull { it.size } ?: mah.poligonlar[0]
                val coords = poly.joinToString(",") { "[${it.second},${it.first}]" }
                """{"type":"Feature","geometry":{"type":"Polygon","coordinates":[[$coords]]},"properties":{"ad":"${mah.ad}","renk":"$renk"}}"""
            }
        style.addSource(GeoJsonSource("merkez-src", """{"type":"FeatureCollection","features":[${merkezFeatures.joinToString(",")}]}"""))
        style.addLayer(FillLayer("merkez-fill", "merkez-src").withProperties(
            fillColor(org.maplibre.android.style.expressions.Expression.get("renk")),
            fillOpacity(0.16f)
        ))
        style.addLayer(LineLayer("merkez-line", "merkez-src").withProperties(
            lineColor(org.maplibre.android.style.expressions.Expression.get("renk")),
            lineWidth(2.2f)
        ))
        val yollarJson = try {
            context.assets.open("dulkadiroglu_merkez_yollar.geojson").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            """{"type":"FeatureCollection","features":[]}"""
        }
        style.addSource(GeoJsonSource("yollar-src", yollarJson))
        style.addLayer(LineLayer("yollar-line", "yollar-src").withProperties(
            lineColor(org.maplibre.android.style.expressions.Expression.get("renk")),
            lineWidth(3.0f),
            lineOpacity(0.9f)
        ))
        style.addSource(GeoJsonSource("draw-src", """{"type":"FeatureCollection","features":[]}"""))
        style.addLayer(FillLayer("draw-fill", "draw-src").withProperties(
            fillColor("#0EA5E9"), fillOpacity(0.18f)
        ))
        style.addLayer(LineLayer("draw-line", "draw-src").withProperties(
            lineColor("#0EA5E9"), lineWidth(3.5f)
        ))
        for (i in 0..3) {
            style.addSource(GeoJsonSource("pafta-src-$i", """{"type":"FeatureCollection","features":[]}"""))
            style.addLayer(FillLayer("pafta-fill-$i", "pafta-src-$i").withProperties(
                fillColor(paftaRenkleri[i]), fillOpacity(0.28f)
            ))
            style.addLayer(LineLayer("pafta-line-$i", "pafta-src-$i").withProperties(
                lineColor(AndroidColor.parseColor(paftaRenkleri[i])), lineWidth(3.0f)
            ))
        }
        // Mevcut GPS Konum İşareti (Ben neredeyim?)
        style.addSource(GeoJsonSource("konum-src", """{"type":"FeatureCollection","features":[]}"""))
        
        style.addLayer(
            SymbolLayer("konum-ok", "konum-src").withProperties(
                iconImage("arac-ok-img"),
                iconSize(1.15f),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                iconRotate(Expression.get("bearing"))
            )
        )
        // Pafta Numaraları (1, 2, 3, 4)
        style.addImage("pafta-bayrak-img", bayrakBitmap())
        style.addSource(GeoJsonSource("pafta-bayrak-src", """{"type":"FeatureCollection","features":[]}"""))
        style.addLayer(
            SymbolLayer("pafta-bayrak-layer", "pafta-bayrak-src").withProperties(
                iconImage("pafta-bayrak-img"),
                iconSize(0.75f),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                iconOffset(arrayOf(0f, -18f))
            )
        )
        style.addSource(GeoJsonSource("pafta-label-src", """{"type":"FeatureCollection","features":[]}"""))
        style.addLayer(
            SymbolLayer("pafta-label-layer", "pafta-label-src").withProperties(
                textField(Expression.get("label")),
                textSize(22f),
                textColor("#FFFFFF"),
                textHaloColor("#0F172A"),
                textHaloWidth(2.0f),
                textAllowOverlap(true),
                textIgnorePlacement(true)
            )
        )
        // Şoför Başlangıç Noktası (BAŞLA)
        style.addSource(GeoJsonSource("baslangic-src", """{"type":"FeatureCollection","features":[]}"""))
        style.addLayer(
            CircleLayer("baslangic-circle", "baslangic-src").withProperties(
                circleRadius(10f),
                circleColor("#16A34A"),
                circleStrokeWidth(4f),
                circleStrokeColor("#FACC15")
            )
        )
        style.addLayer(
            SymbolLayer("baslangic-label", "baslangic-src").withProperties(
                textField(Expression.get("label")),
                textSize(13f),
                textColor("#FACC15"),
                textHaloColor("#0F172A"),
                textHaloWidth(2.0f),
                textOffset(arrayOf(0f, -1.6f)),
                textAllowOverlap(true),
                textIgnorePlacement(true)
            )
        )
    }

    fun katmanlariGuncelle() {
        mapRef?.style?.getSourceAs<org.maplibre.android.style.sources.GeoJsonSource>("arac-iz-source")?.let { src: org.maplibre.android.style.sources.GeoJsonSource ->
            if (PaftaTakipMotoru.izNoktalari.size >= 2) {
                val coords = PaftaTakipMotoru.izNoktalari.joinToString(",") { "[${it.longitude},${it.latitude}]" }
                src.setGeoJson("""{"type":"Feature","geometry":{"type":"LineString","coordinates":[$coords]}}""".trimIndent())
            } else {
                src.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
            }
        }

        val st = styleRef ?: return
        if (izNoktalari.size >= 2) {
            val izPts = izNoktalari.map { org.maplibre.geojson.Point.fromLngLat(it.longitude, it.latitude) }
            st.getSourceAs<GeoJsonSource>("iz-src")?.setGeoJson(org.maplibre.geojson.LineString.fromLngLats(izPts))
        }
        val style = styleRef ?: return
        style.getSourceAs<GeoJsonSource>("pafta-bayrak-src")?.setGeoJson(
            if (paftalar.isEmpty()) """{"type":"FeatureCollection","features":[]}"""
            else {
                val feats = paftalar.mapIndexedNotNull { idx, poly ->
                    val pt = poly.firstOrNull() ?: return@mapIndexedNotNull null
                    """{"type":"Feature","properties":{"label":"${idx + 1}"},"geometry":{"type":"Point","coordinates":[${pt.longitude},${pt.latitude}]}}"""
                }.joinToString(",")
                """{"type":"FeatureCollection","features":[$feats]}"""
            }
        )
        val drawSrc = style.getSourceAs<GeoJsonSource>("draw-src")
        drawSrc?.setGeoJson(polygonGeoJson(cizimNoktalari.toList()))

        for (i in 0..3) {
            val src = style.getSourceAs<GeoJsonSource>("pafta-src-$i")
            if (i < paftalar.size) {
                src?.setGeoJson(polygonGeoJson(paftalar[i]))
            } else {
                src?.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
            }
        }
    
        // Mavi GPS konum noktasını güncelle
        val konumGeo = """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[${mevcutKonum.longitude},${mevcutKonum.latitude}]},"properties":{"bearing":$aracBearing}}]}"""
        if (style.getImage("arac-ok-img") == null) {
            style.addImage("arac-ok-img", aracOkBitmap())
        }
        style.getSourceAs<GeoJsonSource>("konum-src")?.setGeoJson(konumGeo)
        try {
            if (style.getLayer("konum-circle") != null) {
                style.removeLayer("konum-circle")
                
            }
            if (style.getLayer("konum-ok") != null) {
                style.removeLayer("konum-ok")
                style.addLayer(
                    SymbolLayer("konum-ok", "konum-src").withProperties(
                iconImage("arac-ok-img"),
                iconSize(1.15f),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                iconRotate(Expression.get("bearing"))
            )
                )
            }
        } catch (_: Exception) {}

        // Pafta numaralarını (1, 2, 3, 4) ve en yakın başlangıç noktasını hesapla
        val labelFeatures = mutableListOf<String>()
        var enYakinMesafe = Double.MAX_VALUE
        var enYakinNokta: LatLng? = null
        var enYakinPaftaNo = -1

        paftalar.forEachIndexed { idx, pts ->
            if (pts.isNotEmpty()) {
                val avgLat = pts.map { it.latitude }.average()
                val avgLon = pts.map { it.longitude }.average()
                labelFeatures.add(
                    """{"type":"Feature","geometry":{"type":"Point","coordinates":[$avgLon,$avgLat]},"properties":{"label":"${idx + 1}"}}"""
                )
                for (pt in pts) {
                    val dLat = pt.latitude - mevcutKonum.latitude
                    val dLon = pt.longitude - mevcutKonum.longitude
                    val distSq = dLat * dLat + dLon * dLon
                    if (distSq < enYakinMesafe) {
                        enYakinMesafe = distSq
                        enYakinNokta = pt
                        enYakinPaftaNo = idx + 1
                    }
                }
            }
        }
        style.getSourceAs<GeoJsonSource>("pafta-label-src")?.setGeoJson(
            """{"type":"FeatureCollection","features":[${labelFeatures.joinToString(",")}]}"""
        )
        if (enYakinNokta != null && enYakinPaftaNo > 0) {
            style.getSourceAs<GeoJsonSource>("baslangic-src")?.setGeoJson(
                """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[${enYakinNokta!!.longitude},${enYakinNokta!!.latitude}]},"properties":{"label":"BAŞLA (P$enYakinPaftaNo)"}}]}"""
            )
            durumMesaji = "En hızlı başlangıç: Pafta $enYakinPaftaNo köşesi"
        } else {
            style.getSourceAs<GeoJsonSource>("baslangic-src")?.setGeoJson(
                """{"type":"FeatureCollection","features":[]}"""
            )
        }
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

    // Canlı GPS takibi: her 1 saniyede bir araç konumunu, yönünü (bearing) ve 3D kamerayı günceller
    val guncelSurusModu by rememberUpdatedState(surusModu)
    DisposableEffect(surusModu) {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .setMinUpdateDistanceMeters(5f)
            .build()
        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val yeni = LatLng(loc.latitude, loc.longitude)
                mevcutKonum = yeni
                if (loc.hasAccuracy() && loc.accuracy <= 15f && loc.hasBearing() && loc.hasSpeed() && loc.speed > 1.5f) {
                    aracBearing = loc.bearing.toDouble()
                }
                val konumGeo = """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[${yeni.longitude},${yeni.latitude}]},"properties":{"bearing":$aracBearing}}]}"""
                val st = styleRef ?: mapRef?.style
                if (st != null) {
                    if (st.getImage("arac-ok-img") == null) {
                        st.addImage("arac-ok-img", aracOkBitmap())
                    }
                    st.getSourceAs<GeoJsonSource>("konum-src")?.setGeoJson(konumGeo)
                }
                if (guncelSurusModu && loc.hasSpeed() && loc.speed >= 2.0f) {
                    val camPos = org.maplibre.android.camera.CameraPosition.Builder()
                        .target(yeni)
                        .zoom(17.5)
                        .tilt(52.0)
                        .bearing(aracBearing)
                        .build()
                    mapRef?.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 450)
                }
                PaftaTakipMotoru.konumGuncelle(
                    yeniKonum = yeni,
                    aracYonDerece = if (loc.hasBearing() && loc.hasSpeed() && loc.speed >= 2.0f) loc.bearing else null,
                    konus = { msg -> scope.launch { voiceEngine.konus(msg) } },
                    durumGuncelle = { msg -> durumMesaji = msg }
                )
            }
        }
        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (ok) {
            fused.requestLocationUpdates(req, cb, Looper.getMainLooper())
        }
        onDispose {
            fused.removeLocationUpdates(cb)
        }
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
                mevcutKonum = LatLng(loc.latitude, loc.longitude)
                if (loc.hasBearing() && loc.hasSpeed() && loc.speed >= 2.0f) {
                    aracBearing = loc.bearing.toDouble()
                }
                if (surusModu) {
                    val camPos = org.maplibre.android.camera.CameraPosition.Builder()
                        .target(mevcutKonum)
                        .zoom(17.5)
                        .tilt(52.0)
                        .bearing(aracBearing)
                        .build()
                    mapRef?.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 500)
                }
                PaftaTakipMotoru.konumGuncelle(
                    yeniKonum = LatLng(loc.latitude, loc.longitude),
                    aracYonDerece = if (loc.hasBearing() && loc.hasSpeed() && loc.speed >= 2.0f) loc.bearing else null,
                    konus = { msg -> scope.launch { voiceEngine.konus(msg) } },
                    durumGuncelle = { msg -> durumMesaji = msg }
                )
                katmanlariGuncelle()
                if (!surusModu) {
                    mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(mevcutKonum, 16.5))
                }
                durumMesaji = "Konum ortalandı (${String.format("%.4f", loc.latitude)}, ${String.format("%.4f", loc.longitude)})"
            } else {
                mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(mevcutKonum, 13.5))
                durumMesaji = "GPS bekleniyor, Kahramanmaraş merkeze gidildi"
            }
        }
    }

    fun paftayaBol(sayi: Int) {
        if (cizimNoktalari.size < 3) {
            durumMesaji = "Önce Çiz modunda en az 3 köşe noktası ekleyin"
            return
        }
        paftalar = PaftaBolucu.paftalaraBol(cizimNoktalari.toList(), sayi, mevcutKonum)
        katmanlariGuncelle()
        val baslangic = PaftaBolucu.enUygunBaslangic(paftalar.first(), mevcutKonum)
        mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(baslangic, 16.5))
        val mesafeMetre = mevcutKonum.distanceTo(baslangic).toInt()
        val yonBilgi = if (mesafeMetre < 1000) "$mesafeMetre metre" else String.format("%.1f kilometre", mesafeMetre / 1000.0)
        val mesaj = "$sayi pafta en kısa rotaya göre sıralandı. 1 numaralı paftadan başlayın, başlangıç noktası $yonBilgi mesafede."
        durumMesaji = mesaj
        scope.launch {
            voiceEngine.konus(mesaj)
            val cekilenSokaklar = try {
                durumMesaji = "Gerçek sokak isimleri yükleniyor..."
                OverpassSokakCekici.tumPaftalariGetir(paftalar)
            } catch (e: Exception) {
                emptyList()
            }
            if (cekilenSokaklar.isNotEmpty()) {
                sokaklar.clear()
                sokaklar.addAll(cekilenSokaklar)
                seciliPafta = 1
                val merkezler = paftalar.map { PaftaBolucu.paftaMerkezi(it) }
                val gruplar = Array(paftalar.size) { mutableListOf<SokakHedef>() }
                cekilenSokaklar.forEach { s ->
                    val enYakinIdx = merkezler.indices.minByOrNull { idx ->
                        PaftaTakipMotoru.mesafeMetre(s.konum, merkezler[idx])
                    } ?: 0
                    gruplar[enYakinIdx].add(SokakHedef(ad = s.ad, konum = s.konum))
                }
                PaftaTakipMotoru.paftalariSokaklarlaHazirla(
                    merkezler = merkezler,
                    paftaSokaklari = gruplar.toList(),
                    konus = { msg -> scope.launch { voiceEngine.konus(msg) } }
                )
                val bilgi = "${cekilenSokaklar.size} gerçek sokak ${paftalar.size} paftaya dağıtıldı. 1. pafta başlangıç bayrağına yönelin."
                durumMesaji = bilgi
                voiceEngine.konus(bilgi)
            } else {
                durumMesaji = "$sayi pafta hazır (bu alanda isimli sokak bulunamadı)"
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
                        val hamKucuk = text.lowercase()
                        val yakalananSayi = sonuc.paftaSayisi ?: when {
                            "4" in hamKucuk || "dört" in hamKucuk || "dort" in hamKucuk -> 4
                            "3" in hamKucuk || "üç" in hamKucuk || "uc" in hamKucuk -> 3
                            "2" in hamKucuk || "iki" in hamKucuk -> 2
                            else -> 0
                        }
                        val temizMahalle = if (!sonuc.mahalle.isNullOrBlank() && sonuc.mahalle != "null") {
                            sonuc.mahalle
                        } else {
                            text.replace(
                                Regex("(?i)(mahallesi|mahalle|mah\\.?|pafta|paftaya|böl|bol|bölün|ayır|ikiye|üçe|dörde|2|3|4|iki|üç|dört|ilaçla|git|göster|ve|ile|lütfen)"),
                                " "
                            ).replace(Regex("\\s+"), " ").trim()
                        }
                        var bulunanAd: String? = null
                        if (temizMahalle.length >= 2) {
                            // Eski çizim, pafta ve sokakları kesin sıfırla
                            cizimNoktalari.clear()
                            paftalar = emptyList()
                            PaftaTakipMotoru.sifirla()
                            sokaklar.clear()
                            seciliPafta = null
                            katmanlariGuncelle()

                            val aramaAdaylari = mutableListOf(
                                "$temizMahalle Mahallesi, Kahramanmaraş, Türkiye",
                                "$temizMahalle, Kahramanmaraş, Türkiye"
                            )
                            val kucuk = temizMahalle.lowercase()
                            if (kucuk.contains("eyüp") && !kucuk.contains(" ")) {
                                val ayrilmis = kucuk.replace("eyüpsultan", "Eyüp Sultan").replace("eyupsultan", "Eyüp Sultan")
                                aramaAdaylari.add(0, "$ayrilmis Mahallesi, Kahramanmaraş, Türkiye")
                            }

                            // ÖNCE yerel Dulkadiroğlu GeoJSON (105 mahalle) içinde ara
                            val yerelMah = MahalleRepo.isimleAra(context, temizMahalle)
                            if (yerelMah != null && yerelMah.poligonlar.isNotEmpty()) {
                                val enBuyukPoly = yerelMah.poligonlar.maxByOrNull { it.size } ?: yerelMah.poligonlar[0]
                                cizimNoktalari.clear()
                                enBuyukPoly.forEach { (lat, lon) -> cizimNoktalari.add(LatLng(lat, lon)) }
                                bulunanAd = yerelMah.ad
                                katmanlariGuncelle()
                                val avgLat = enBuyukPoly.map { it.first }.average()
                                val avgLon = enBuyukPoly.map { it.second }.average()
                                mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(avgLat, avgLon), 14.2))
                            } else try {
                                val geo = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    for (sorguMetni in aramaAdaylari.distinct()) {
                                        val q = java.net.URLEncoder.encode(sorguMetni, "UTF-8")
                                        val url = java.net.URL(
                                            "https://nominatim.openstreetmap.org/search?q=$q" +
                                            "&format=json&limit=10&polygon_geojson=1" +
                                            "&viewbox=36.50,38.10,37.70,37.10&bounded=1"
                                        )
                                        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                                            setRequestProperty("User-Agent", "FSConnect-Ilaclama/1.0 (fatih@fsconnect.com.tr)")
                                            connectTimeout = 6000
                                            readTimeout = 6000
                                        }
                                        val body = conn.inputStream.bufferedReader().readText()
                                        val arr = org.json.JSONArray(body)
                                        var secilenObj: org.json.JSONObject? = null
                                        for (idx in 0 until arr.length()) {
                                            val aday = arr.getJSONObject(idx)
                                            val latA = aday.optString("lat", "0").toDoubleOrNull() ?: 0.0
                                            val lonA = aday.optString("lon", "0").toDoubleOrNull() ?: 0.0
                                            val marasIci = (latA in 37.10..38.10 && lonA in 36.50..37.70)
                                            if (!marasIci) continue
                                            val gTip = aday.optJSONObject("geojson")?.optString("type")
                                            val sinif = aday.optString("class", "")
                                            val tip = aday.optString("type", "")
                                            val mahalleMi = (sinif == "boundary" || tip == "administrative" || tip == "suburb" || tip == "neighbourhood")
                                            if (mahalleMi && (gTip == "Polygon" || gTip == "MultiPolygon")) {
                                                secilenObj = aday
                                                break
                                            }
                                        }
                                        if (secilenObj != null) {
                                            val merkez = LatLng(secilenObj.getDouble("lat"), secilenObj.getDouble("lon"))
                                            val display = secilenObj.optString("display_name", temizMahalle).substringBefore(",")
                                            val polyPts = mutableListOf<LatLng>()
                                            val gj = secilenObj.optJSONObject("geojson")
                                            if (gj != null) {
                                                val tip = gj.optString("type")
                                                val coords = gj.optJSONArray("coordinates")
                                                val halka = when (tip) {
                                                    "Polygon" -> coords?.optJSONArray(0)
                                                    "MultiPolygon" -> coords?.optJSONArray(0)?.optJSONArray(0)
                                                    else -> null
                                                }
                                                if (halka != null) {
                                                    val adim = maxOf(1, halka.length() / 60)
                                                    for (i in 0 until halka.length() step adim) {
                                                        val pt = halka.optJSONArray(i) ?: continue
                                                        polyPts.add(LatLng(pt.getDouble(1), pt.getDouble(0)))
                                                    }
                                                }
                                            }
                                            if (polyPts.size >= 3) {
                                                return@withContext Triple(merkez, polyPts, display)
                                            }
                                        }
                                    }
                                    null
                                }
                                if (geo != null) {
                                    bulunanAd = geo.third
                                    mapRef?.moveCamera(CameraUpdateFactory.newLatLngZoom(geo.first, 14.5))
                                    cizimNoktalari.clear()
                                    cizimNoktalari.addAll(geo.second)
                                    katmanlariGuncelle()
                                }
                            } catch (_: Exception) {}
                        }

                        val cevap = if (sonuc.aksiyon == "bol_ve_baslat" || yakalananSayi in 2..4) {
                            val sayi = if (yakalananSayi in 2..4) yakalananSayi else (sonuc.paftaSayisi ?: 2)
                            if (cizimNoktalari.size >= 3) {
                                paftayaBol(sayi)
                                "${bulunanAd ?: temizMahalle} $sayi paftaya bölündü"
                            } else {
                                "$temizMahalle için Kahramanmaraş sınırında mahalle poligonu bulunamadı."
                            }
                        } else if (bulunanAd != null) {
                            "$bulunanAd sınırı çizildi"
                        } else {
                            "$temizMahalle için Kahramanmaraş sınırında mahalle poligonu bulunamadı."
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

    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    onCreate(null)
                    getMapAsync { map ->
                        mapRef = map
                        map.setStyle(
                            Style.Builder().fromUri(haritaStilUri(geceModu))
                        ) { style ->
                            style.mahalleSinirlariniEkle()
                            katmanlariKur(style)
                            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(37.5847, 36.9371), 13.0))
                        }

                        map.addOnMapClickListener { point ->
                            val yakinSokakIdx = sokaklar.indexOfFirst { s -> s.konum.distanceTo(point) < 45.0 }
                            if (cizimModu && !gezinmeModu && yakinSokakIdx >= 0) {
                                val silinen = sokaklar.removeAt(yakinSokakIdx)
                                katmanlariGuncelle()
                                durumMesaji = "Yol silindi: ${silinen.ad} (kalan: ${sokaklar.size})"
                                true
                            } else if (cizimModu && !gezinmeModu) {
                                cizimNoktalari.add(point)
                                katmanlariGuncelle()
                                durumMesaji = "Nokta eklendi (${cizimNoktalari.size} köşe)"
                                true
                            } else {
                                false
                            }
                        }
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .background(Color(0xDD111827), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = durumMesaji,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
            Box {
                TextButton(onClick = { sesMenuAcik = true }) {
                    Text(seciliSes, color = Color(0xFF93C5FD))
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Ses Seç",
                        tint = Color(0xFF93C5FD)
                    )
                }
                DropdownMenu(
                    expanded = sesMenuAcik,
                    onDismissRequest = { sesMenuAcik = false }
                ) {
                    voiceEngine.desteklenenSesler.forEach { sesAdi ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (sesAdi == seciliSes) "✓ $sesAdi" else sesAdi,
                                    color = if (sesAdi == seciliSes) Color(0xFF38BDF8) else Color.Unspecified
                                )
                            },
                            onClick = {
                                seciliSes = sesAdi
                                voiceEngine.sesSec(sesAdi)
                                sesMenuAcik = false
                                durumMesaji = "Ses değiştirildi: $sesAdi"
                                scope.launch {
                                    voiceEngine.konus("Merhaba Fatih... Şu an $sesAdi sesiyle konuşuyorum. Beğendiysen bu seste kalabilirim.") { d ->
                                        durumMesaji = d
                                    }
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = {
                    scope.launch {
                        voiceEngine.konus("Sistemler hazır, sineklere saldırabiliriz... Hehe.") { d -> durumMesaji = d }
                    }
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.VolumeUp, contentDescription = "Ses Test", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Ses", fontSize = 12.sp, maxLines = 1)
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = { mahalleDialogAcik = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("Mahalle", fontSize = 12.sp, maxLines = 1)
            }
            Spacer(Modifier.width(2.dp))
            Button(
                onClick = {
                    geceModu = !geceModu
                    mapRef?.setStyle(Style.Builder().fromUri(haritaStilUri(geceModu))) { style ->
                        katmanlariKur(style)
                        katmanlariGuncelle()
                    }
                    durumMesaji = if (geceModu) "Uydu görünümü (Google)" else "Normal harita (Google)"
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text(if (geceModu) "Normal" else "Uydu", fontSize = 12.sp, maxLines = 1)
            }
            }
        }

        if (false && cizimModu && !gezinmeModu) { // Harita kilidi kapatildi
            @OptIn(ExperimentalComposeUiApi::class)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInteropFilter { event ->
                        val map = mapRef ?: return@pointerInteropFilter false
                        val latLng = map.projection.fromScreenLocation(PointF(event.x, event.y))
                        when (event.action) {
                            MotionEvent.ACTION_DOWN -> {
                                cizimNoktalari.clear()
                                cizimNoktalari.add(latLng)
                                katmanlariGuncelle()
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                val son = cizimNoktalari.lastOrNull()
                                // Parmak titremesini önlemek için 35m aralıkla nokta al
                                if (son == null || son.distanceTo(latLng) > 35.0) {
                                    cizimNoktalari.add(latLng)
                                    katmanlariGuncelle()
                                }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                if (cizimNoktalari.size >= 3) {
                                    // Douglas-Peucker benzeri akıllı sadeleştirme (~25m tolerans)
                                    val temiz = mutableListOf<LatLng>()
                                    temiz.add(cizimNoktalari.first())
                                    for (i in 1 until cizimNoktalari.lastIndex) {
                                        val onceki = temiz.last()
                                        val simdiki = cizimNoktalari[i]
                                        val sonraki = cizimNoktalari[i + 1]
                                        if (onceki.distanceTo(simdiki) > 45.0 || simdiki.distanceTo(sonraki) > 90.0) {
                                            temiz.add(simdiki)
                                        }
                                    }
                                    if (temiz.last().distanceTo(cizimNoktalari.last()) > 20.0) {
                                        temiz.add(cizimNoktalari.last())
                                    }
                                    cizimNoktalari.clear()
                                    cizimNoktalari.addAll(temiz)
                                    katmanlariGuncelle()
                                    durumMesaji = "Temiz çizim hazır (${cizimNoktalari.size} köşe) — Şimdi paftaya bölebilirsiniz"
                                }
                                true
                            }
                            else -> false
                        }
                    }
            )
        }

        if (cizimModu) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, bottom = 108.dp, end = 88.dp)
                    .horizontalScroll(rememberScrollState())
                    .background(Color(0xEE1E293B), RoundedCornerShape(16.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { gezinmeModu = !gezinmeModu },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (gezinmeModu) Color(0xFF475569) else Color(0xFFD97706)
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(if (gezinmeModu) "Gez" else "Çiz", color = Color.White)
                }
                IconButton(onClick = {
                    val loc = try {
                        mapRef?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation
                    } catch (_: Exception) { null }
                    if (loc != null) {
                        cizimNoktalari.add(LatLng(loc.latitude, loc.longitude))
                        katmanlariGuncelle()
                        durumMesaji = "GPS konumu köşe olarak eklendi (${cizimNoktalari.size})"
                    } else {
                        durumMesaji = "GPS konumu henüz hazır değil"
                    }
                }) {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = "Burayı Ekle", tint = Color(0xFF38BDF8))
                }
                IconButton(onClick = {
                    if (cizimNoktalari.isNotEmpty()) {
                        cizimNoktalari.removeAt(cizimNoktalari.lastIndex)
                        katmanlariGuncelle()
                        durumMesaji = "Son köşe silindi (${cizimNoktalari.size} kaldı)"
                    }
                }) {
                    Icon(Icons.Default.Undo, contentDescription = "Geri Al", tint = Color.White)
                }
                IconButton(onClick = {
                    cizimNoktalari.clear()
                    katmanlariGuncelle()
                    durumMesaji = "Çizim temizlendi"
                }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Temizle", tint = Color(0xFFF87171))
                }
                listOf(2, 3, 4).forEach { sayi ->
                    Button(
                        onClick = {
                            if (cizimNoktalari.size >= 3) {
                                paftayaBol(sayi)
                                durumMesaji = "Alan $sayi paftaya bölündü"
                            } else {
                                durumMesaji = "Bölmek için en az 3 köşe ekleyin"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("${sayi} Böl", color = Color.White)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End
        ) {
            FloatingActionButton(
                onClick = {
                    val hedef = mevcutKonum ?: mapRef?.cameraPosition?.target
                    if (hedef != null) {
                        val uri = android.net.Uri.parse("google.streetview:cbll=${hedef.latitude},${hedef.longitude}")
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                            setPackage("com.google.android.apps.maps")
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            val webUri = android.net.Uri.parse("https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=${hedef.latitude},${hedef.longitude}")
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, webUri))
                        }
                    } else {
                        durumMesaji = "Street View için önce konum veya harita noktası seçin"
                    }
                },
                containerColor = Color(0xFFEAB308)
            ) {
                Icon(Icons.Default.Streetview, contentDescription = "Street View", tint = Color.Black)
            }
            FloatingActionButton(
                onClick = {
                    cizimModu = !cizimModu
                    if (cizimModu) {
                        val hedef = mevcutKonum ?: mapRef?.cameraPosition?.target
                        if (hedef != null) {
                            val mevcutZoom = mapRef?.cameraPosition?.zoom ?: 13.0
                            if (mevcutZoom < 15.5) {
                                mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(hedef, 16.0))
                            }
                        }
                        gezinmeModu = false
                        durumMesaji = "Kendim Çiz açık — Haritaya dokunarak köşe ekleyin"
                    }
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
                onClick = {
                    val hedef = cizimNoktalari.firstOrNull()
                    if (hedef != null) {
                        val ortLat = cizimNoktalari.map { it.latitude }.average()
                        val ortLng = cizimNoktalari.map { it.longitude }.average()
                        mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(ortLat, ortLng), 15.5))
                        durumMesaji = "Araç ve pafta ortalandı"
                    } else {
                        konumaGit()
                        surusModu = !surusModu
                        if (surusModu) {
                            val camPos = org.maplibre.android.camera.CameraPosition.Builder()
                                .target(mevcutKonum)
                                .zoom(17.5)
                                .tilt(52.0)
                                .bearing(aracBearing)
                                .build()
                            mapRef?.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 600)
                            durumMesaji = "3D Sürüş Modu Aktif (ekrana dokunmadan takip)"
                        } else {
                            val camPos = org.maplibre.android.camera.CameraPosition.Builder()
                                .target(mevcutKonum)
                                .zoom(14.5)
                                .tilt(0.0)
                                .bearing(0.0)
                                .build()
                            mapRef?.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 600)
                            durumMesaji = "Kuşbakışı harita modu"
                        }
                    }
                },
                containerColor = if (surusModu) Color(0xFF16A34A) else Color(0xFF0F766E)
            ) {
                Icon(Icons.Default.DirectionsCar, contentDescription = "3D Sürüş Modu", tint = Color.White)
            }
            FloatingActionButton(
                onClick = { konumaGit() },
                containerColor = Color(0xFF2563EB)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Konumum", tint = Color.White)
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 4.dp)
        ) {
        SokakTakipPaneli(
            sokaklar = sokaklar.toList(),
            seciliPafta = seciliPafta,
            onPaftaSec = { seciliPafta = it },
            onDurumDegistir = { id ->
                val idx = sokaklar.indexOfFirst { it.id == id }
                if (idx != -1) {
                    val eski = sokaklar[idx]
                    val yeniDurum = !eski.tamamlandi
                    sokaklar[idx] = eski.copy(tamamlandi = yeniDurum)
                    if (yeniDurum) {
                        val buPaftaSokaklari = sokaklar.filter { it.paftaNo == eski.paftaNo }
                        if (buPaftaSokaklari.isNotEmpty() && buPaftaSokaklari.all { it.tamamlandi }) {
                            val sonrakiPaftaNo = eski.paftaNo + 1
                            if (sonrakiPaftaNo <= paftalar.size) {
                                seciliPafta = sonrakiPaftaNo
                                val sonrakiPafta = paftalar[sonrakiPaftaNo - 1]
                                val baslangic = PaftaBolucu.enUygunBaslangic(sonrakiPafta, mevcutKonum)
                                mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(baslangic, 16.5))
                                val mesafe = mevcutKonum.distanceTo(baslangic).toInt()
                                val yonBilgi = if (mesafe < 1000) "$mesafe metre" else String.format("%.1f kilometre", mesafe / 1000.0)
                                val mesaj = "${eski.paftaNo} numaralı pafta tamamlandı! Şimdi $sonrakiPaftaNo numaralı paftaya geçin, başlangıç noktası $yonBilgi mesafede."
                                durumMesaji = mesaj
                                scope.launch { voiceEngine.konus(mesaj) { d -> durumMesaji = d } }
                            } else if (sokaklar.all { it.tamamlandi }) {
                                val mesaj = "Tebrikler, mahalledeki tüm paftalar ve sokaklar tamamlandı!"
                                durumMesaji = mesaj
                                scope.launch { voiceEngine.konus(mesaj) { d -> durumMesaji = d } }
                            }
                        }
                    }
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

    if (mahalleDialogAcik) {
        MahalleSecimDialog(
            mahalleler = tumMahalleler,
            onDismiss = { mahalleDialogAcik = false },
            onSec = { secilen ->
                mahalleDialogAcik = false
                if (secilen.poligonlar.isNotEmpty()) {
                    val enBuyukPoly = secilen.poligonlar.maxByOrNull { it.size } ?: secilen.poligonlar[0]
                    cizimNoktalari.clear()
                    paftalar = emptyList()
                    sokaklar.clear()
                    seciliPafta = null
                    enBuyukPoly.forEach { (lat, lon) -> cizimNoktalari.add(LatLng(lat, lon)) }
                    katmanlariGuncelle()
                    val avgLat = enBuyukPoly.map { it.first }.average()
                    val avgLon = enBuyukPoly.map { it.second }.average()
                    mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(avgLat, avgLon), 14.5))
                    val merkezPalet = listOf(
                        "#EF4444", "#F97316", "#F59E0B", "#EAB308", "#84CC16",
                        "#22C55E", "#10B981", "#14B8A6", "#06B6D4", "#0EA5E9",
                        "#3B82F6", "#6366F1", "#8B5CF6", "#A855F7", "#D946EF",
                        "#EC4899", "#F43F5E"
                    )
                    val mIdx = tumMahalleler.filter { it.tur.equals("MERKEZ", ignoreCase = true) }.indexOfFirst { it.ad == secilen.ad }
                    val secilenRenk = if (mIdx >= 0) merkezPalet[mIdx % merkezPalet.size] else "#0EA5E9"
                    scope.launch {
                        val yolGeo = OverpassSokakCekici.mahalleYolGeoJsonGetir(
                            enBuyukPoly.map { LatLng(it.first, it.second) },
                            secilenRenk
                        )
                        styleRef?.getSourceAs<GeoJsonSource>("yollar-src")?.setGeoJson(yolGeo)
                    }
                    durumMesaji = "${secilen.ad} yerleşim alanı taranıyor..."
                    scope.launch {
                        val yerlesim = YerlesimCekici.yerlesimSiniriGetir(enBuyukPoly)
                        if (yerlesim != null && yerlesim.size >= 3) {
                            cizimNoktalari.clear()
                            cizimNoktalari.addAll(yerlesim)
                            katmanlariGuncelle()
                            val yLat = yerlesim.map { it.latitude }.average()
                            val yLon = yerlesim.map { it.longitude }.average()
                            mapRef?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(yLat, yLon), 15.0))
                            durumMesaji = "${secilen.ad} yerleşim sınırı çizildi (boş arazi hariç)"
                        } else {
                            durumMesaji = "${secilen.ad} idari sınırı yüklendi (yerleşim detayı bulunamadı)"
                        }
                    }
                }
            }
        )
    }

}
