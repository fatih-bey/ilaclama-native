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

        // Önce landuse=residential ve building noktalarını çek
        val query = """
            [out:json][timeout:20];
            (
              way["landuse"="residential"]($minLat,$minLon,$maxLat,$maxLon);
              way["building"]($minLat,$minLon,$maxLat,$maxLon);
              way["highway"~"^(residential|living_street|unclassified|tertiary)$"]($minLat,$minLon,$maxLat,$maxLon);
            );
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

                val noktalar = mutableListOf<Pair<Double, Double>>()
                for (i in 0 until elements.length()) {
                    val el = elements.getJSONObject(i)
                    val geom = el.optJSONArray("geometry") ?: continue
                    // Performans için seyrelterek al
                    val step = if (geom.length() > 10) 2 else 1
                    for (j in 0 until geom.length() step step) {
                        val pt = geom.getJSONObject(j)
                        val lat = pt.optDouble("lat")
                        val lon = pt.optDouble("lon")
                        if (noktaPoligonIcindeMi(lat, lon, idariSinir)) {
                            noktalar.add(lat to lon)
                        }
                    }
                }

                if (noktalar.size < 6) return@withContext null

                val hull = convexHull(noktalar)
                if (hull.size < 3) return@withContext null

                hull.map { LatLng(it.first, it.second) }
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

    private fun cross(o: Pair<Double, Double>, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        return (a.second - o.second) * (b.first - o.first) - (a.first - o.first) * (b.second - o.second)
    }

    // Andrew's monotone chain Convex Hull (yerleşim noktalarını dıştan saran en dar sınır)
    private fun convexHull(points: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        val sorted = points.distinct().sortedWith(compareBy({ it.second }, { it.first }))
        if (sorted.size <= 2) return sorted

        val lower = mutableListOf<Pair<Double, Double>>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(p)
        }

        val upper = mutableListOf<Pair<Double, Double>>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(p)
        }

        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }
}
