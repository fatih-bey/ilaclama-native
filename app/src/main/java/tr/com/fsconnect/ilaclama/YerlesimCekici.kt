package tr.com.fsconnect.ilaclama

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import java.util.concurrent.TimeUnit
import kotlin.math.*

object YerlesimCekici {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun yerlesimSiniriGetir(
        idariSinir: List<Pair<Double, Double>>
    ): List<LatLng>? = withContext(Dispatchers.IO) {
        if (idariSinir.size < 3) return@withContext null

        val minLat = idariSinir.minOf { it.first }
        val maxLat = idariSinir.maxOf { it.first }
        val minLon = idariSinir.minOf { it.second }
        val maxLon = idariSinir.maxOf { it.second }

        // Sadece mahalle içi binaların merkez noktalarını çek (hızlı: out center)
        val query = """
            [out:json][timeout:15];
            way["building"]($minLat,$minLon,$maxLat,$maxLon);
            out center;
        """.trimIndent()

        try {
            val body = query.toRequestBody("text/plain".toMediaType())
            val req = Request.Builder()
                .url("https://overpass-api.de/api/interpreter")
                .header("User-Agent", "FSConnect-Ilaclama/1.0")
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val jsonStr = resp.body?.string() ?: return@withContext null
                val elements = JSONObject(jsonStr).optJSONArray("elements") ?: return@withContext null

                val noktalar = mutableListOf<Pair<Double, Double>>()
                for (i in 0 until elements.length()) {
                    val el = elements.getJSONObject(i)
                    val center = el.optJSONObject("center") ?: continue
                    val lat = center.optDouble("lat")
                    val lon = center.optDouble("lon")
                    if (noktaPoligonIcindeMi(lat, lon, idariSinir)) {
                        noktalar.add(lat to lon)
                    }
                }

                if (noktalar.size < 10) return@withContext null

                // 1. Uzaktaki tek tük dağınık binaları/ahırları ele (sadece yoğun yerleşim kümesi kalsın)
                val gridSize = 0.0012 // ~120m kareler
                val hucreler = noktalar.groupBy {
                    (floor(it.first / gridSize).toInt()) to (floor(it.second / gridSize).toInt())
                }
                val yogunNoktalar = hucreler.values
                    .filter { it.size >= 3 }
                    .flatten()

                val kullanilacak = if (yogunNoktalar.size >= 10) yogunNoktalar else noktalar

                // 2. Radyal (36 dilim) sıkı zarf: convexHull gibi boşluğu kesip atmaz, iç bükey kıvrımları takip eder
                val avgLat = kullanilacak.map { it.first }.average()
                val avgLon = kullanilacak.map { it.second }.average()
                val dilimSayisi = 36
                val dilimNoktalari = Array<Pair<Double, Double>?>(dilimSayisi) { null }
                val dilimMesafe = DoubleArray(dilimSayisi) { -1.0 }

                for (p in kullanilacak) {
                    val dLat = p.first - avgLat
                    val dLon = p.second - avgLon
                    val dist = sqrt(dLat * dLat + dLon * dLon)
                    var angle = Math.toDegrees(atan2(dLat, dLon))
                    if (angle < 0) angle += 360.0
                    val idx = ((angle / 360.0) * dilimSayisi).toInt().coerceIn(0, dilimSayisi - 1)
                    if (dist > dilimMesafe[idx]) {
                        dilimMesafe[idx] = dist
                        dilimNoktalari[idx] = p
                    }
                }

                val sonuc = dilimNoktalari.filterNotNull()
                if (sonuc.size < 4) return@withContext null

                // İlk noktayı sona ekleyerek poligonu kapat
                (sonuc + sonuc.first()).map { LatLng(it.first, it.second) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun noktaPoligonIcindeMi(lat: Double, lon: Double, poly: List<Pair<Double, Double>>): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val xi = poly[i].first; val yi = poly[i].second
            val xj = poly[j].first; val yj = poly[j].second
            val intersect = ((yi > lon) != (yj > lon)) &&
                (lat < (xj - xi) * (lon - yi) / (yj - yi + 1e-12) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }
}
