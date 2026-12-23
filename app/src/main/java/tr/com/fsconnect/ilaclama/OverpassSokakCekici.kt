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

object OverpassSokakCekici {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    /**
     * Verilen pafta poligonunun bounding-box icindeki gercek sokak/cadde isimlerini ceker.
     */
    suspend fun paftadakiSokaklariGetir(
        pafta: List<LatLng>,
        paftaNo: Int
    ): List<SokakKaydi> = withContext(Dispatchers.IO) {
        if (pafta.isEmpty()) return@withContext emptyList()

        val minLat = pafta.minOf { it.latitude }
        val maxLat = pafta.maxOf { it.latitude }
        val minLng = pafta.minOf { it.longitude }
        val maxLng = pafta.maxOf { it.longitude }

        val sorgu = """
            [out:json][timeout:20];
            way["highway"]["name"]($minLat,$minLng,$maxLat,$maxLng);
            out center tags;
        """.trimIndent()

        val body = "data=${java.net.URLEncoder.encode(sorgu, "UTF-8")}"
            .toRequestBody("application/x-www-form-urlencoded".toMediaType())

        val request = Request.Builder()
            .url("https://overpass-api.de/api/interpreter")
            .header("User-Agent", "FS-Ilaclama-Native/1.0 (fsconnect.com.tr)")
            .post(body)
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) return@withContext emptyList()

            val elements = JSONObject(raw).optJSONArray("elements") ?: return@withContext emptyList()
            val hamListe = mutableListOf<SokakKaydi>()

            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val ad = tags.optString("name").trim()
                if (ad.isEmpty()) continue

                val center = el.optJSONObject("center") ?: continue
                val lat = center.optDouble("lat", Double.NaN)
                val lon = center.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue

                hamListe.add(
                    SokakKaydi(
                        id = "p${paftaNo}_${el.optLong("id")}",
                        ad = ad,
                        paftaNo = paftaNo,
                        konum = LatLng(lat, lon),
                        tamamlandi = false
                    )
                )
            }

            hamListe.distinctBy { it.ad.lowercase() }.sortedBy { it.ad }
        }
    }

    /**
     * Tum paftalari sirayla sorgulayıp tek bir liste halinde dondurur.
     */
    suspend fun tumPaftalariGetir(paftalar: List<List<LatLng>>): List<SokakKaydi> {
        val sonuc = mutableListOf<SokakKaydi>()
        paftalar.forEachIndexed { index, pafta ->
            sonuc.addAll(paftadakiSokaklariGetir(pafta, index + 1))
        }
        return sonuc
    }
}
