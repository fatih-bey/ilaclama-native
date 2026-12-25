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
     * Bir noktanın (sokak merkezinin) verilen pafta poligonu içinde olup olmadığını kontrol eder (Ray Casting).
     */
    private fun poligonIcindeMi(nokta: LatLng, poligon: List<LatLng>): Boolean {
        if (poligon.size < 3) return true
        val x = nokta.longitude
        val y = nokta.latitude
        var icerde = false
        var j = poligon.lastIndex
        for (i in poligon.indices) {
            val xi = poligon[i].longitude
            val yi = poligon[i].latitude
            val xj = poligon[j].longitude
            val yj = poligon[j].latitude
            val kesisir = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-12) + xi)
            if (kesisir) icerde = !icerde
            j = i
        }
        return icerde
    }

    /**
     * Verilen pafta poligonunun içindeki gerçek sokak/cadde isimlerini çeker.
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

                val konum = LatLng(lat, lon)
                if (!poligonIcindeMi(konum, pafta)) continue

                hamListe.add(
                    SokakKaydi(
                        id = "p${paftaNo}_${el.optLong("id")}",
                        ad = ad,
                        paftaNo = paftaNo,
                        konum = konum,
                        tamamlandi = false
                    )
                )
            }

            hamListe.distinctBy { it.ad.lowercase() }.sortedBy { it.ad }
        }
    }

    /**
     * Tüm paftaları sırayla sorgulayıp tek bir liste halinde döndürür.
     */
    suspend fun tumPaftalariGetir(paftalar: List<List<LatLng>>): List<SokakKaydi> {
        val sonuc = mutableListOf<SokakKaydi>()
        val eklenenAdlar = mutableSetOf<String>()
        paftalar.forEachIndexed { index, pafta ->
            val liste = paftadakiSokaklariGetir(pafta, index + 1)
            for (s in liste) {
                val anahtar = s.ad.lowercase()
                if (eklenenAdlar.add(anahtar)) {
                    sonuc.add(s)
                }
            }
        }
        return sonuc
    }

    /**
     * Verilen mahalle poligonunun icindeki tum sokak/yol cizgilerini (LineString)
     * mahalle siniriyla ayni renkte GeoJSON olarak dondurur.
     */
    suspend fun mahalleYolGeoJsonGetir(
        poligon: List<LatLng>,
        renk: String
    ): String = withContext(Dispatchers.IO) {
        if (poligon.size < 3) return@withContext """{"type":"FeatureCollection","features":[]}"""
        val minLat = poligon.minOf { it.latitude }
        val maxLat = poligon.maxOf { it.latitude }
        val minLng = poligon.minOf { it.longitude }
        val maxLng = poligon.maxOf { it.longitude }

        val sorgu = """
            [out:json][timeout:25];
            way["highway"~"^(residential|living_street|unclassified|tertiary|secondary|primary|service|road)$"]($minLat,$minLng,$maxLat,$maxLng);
            out geom tags;
        """.trimIndent()

        val body = "data=${java.net.URLEncoder.encode(sorgu, "UTF-8")}"
            .toRequestBody("application/x-www-form-urlencoded".toMediaType())

        val request = Request.Builder()
            .url("https://overpass-api.de/api/interpreter")
            .header("User-Agent", "FS-Ilaclama-Native/1.0 (fsconnect.com.tr)")
            .post(body)
            .build()

        val features = mutableListOf<String>()
        try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext """{"type":"FeatureCollection","features":[]}"""
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@withContext """{"type":"FeatureCollection","features":[]}"""
                val elements = JSONObject(raw).optJSONArray("elements") ?: return@withContext """{"type":"FeatureCollection","features":[]}"""
                for (i in 0 until elements.length()) {
                    val el = elements.optJSONObject(i) ?: continue
                    val geom = el.optJSONArray("geometry") ?: continue
                    if (geom.length() < 2) continue
                    val tags = el.optJSONObject("tags")
                    val ad = (tags?.optString("name") ?: "İsimsiz Yol").replace("\"", "")
                    val id = el.optLong("id")
                    val pts = mutableListOf<LatLng>()
                    for (j in 0 until geom.length()) {
                        val pt = geom.optJSONObject(j) ?: continue
                        val lat = pt.optDouble("lat", Double.NaN)
                        val lon = pt.optDouble("lon", Double.NaN)
                        if (!lat.isNaN() && !lon.isNaN()) pts.add(LatLng(lat, lon))
                    }
                    val iceride = pts.filter { poligonIcindeMi(it, poligon) }
                    if (iceride.size >= 2) {
                        val coords = iceride.joinToString(",") { "[${it.longitude},${it.latitude}]" }
                        features.add("""{"type":"Feature","geometry":{"type":"LineString","coordinates":[$coords]},"properties":{"id":"$id","ad":"$ad","renk":"$renk"}}""")
                    }
                }
            }
        } catch (_: Exception) {}
        """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""
    }
}