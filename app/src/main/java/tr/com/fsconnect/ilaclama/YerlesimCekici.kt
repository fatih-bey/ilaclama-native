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
import kotlin.math.abs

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

        // Sadece GERÇEK yerleşim adası (landuse=residential) poligonlarını çek
        val query = """
            [out:json][timeout:15];
            way["landuse"="residential"]($minLat,$minLon,$maxLat,$maxLon);
            out geom;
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

                var enIyiPoligon: List<Pair<Double, Double>>? = null
                var enBuyukAlan = 0.0

                for (i in 0 until elements.length()) {
                    val el = elements.getJSONObject(i)
                    val geom = el.optJSONArray("geometry") ?: continue
                    if (geom.length() < 4) continue

                    val poly = ArrayList<Pair<Double, Double>>(geom.length())
                    var icerdekiSayi = 0
                    for (j in 0 until geom.length()) {
                        val pt = geom.getJSONObject(j)
                        val lat = pt.optDouble("lat")
                        val lon = pt.optDouble("lon")
                        poly.add(lat to lon)
                        if (noktaPoligonIcindeMi(lat, lon, idariSinir)) {
                            icerdekiSayi++
                        }
                    }

                    // Noktaların en az %60'ı bu mahallenin idari sınırı içindeyse kabul et (yan mahalleye taşmasın)
                    if (icerdekiSayi.toDouble() / poly.size >= 0.60) {
                        val alan = poligonAlani(poly)
                        if (alan > enBuyukAlan) {
                            enBuyukAlan = alan
                            enIyiPoligon = poly
                        }
                    }
                }

                enIyiPoligon?.map { LatLng(it.first, it.second) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun poligonAlani(poly: List<Pair<Double, Double>>): Double {
        var area = 0.0
        var j = poly.size - 1
        for (i in poly.indices) {
            area += (poly[j].second + poly[i].second) * (poly[j].first - poly[i].first)
            j = i
        }
        return abs(area / 2.0)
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
