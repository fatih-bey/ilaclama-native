package tr.com.fsconnect.ilaclama

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class MahalleSinir(
    val ad: String,
    val tur: String,        // "MERKEZ" veya "KIRSAL"
    val turDetay: String,
    val kimlikNo: String,
    val mahId: String,
    val poligonlar: List<List<Pair<Double, Double>>> // (lat, lon)
)

object MahalleRepo {
    @Volatile
    private var cache: List<MahalleSinir>? = null
    private val trLocale = Locale("tr", "TR")

    fun yukle(
        context: Context,
        assetName: String = "dulkadiroglu_mahalleler.geojson"
    ): List<MahalleSinir> {
        cache?.let { return it }
        val jsonText = context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val features = JSONObject(jsonText).getJSONArray("features")
        val liste = ArrayList<MahalleSinir>(features.length())

        for (i in 0 until features.length()) {
            val feat = features.getJSONObject(i)
            val props = feat.getJSONObject("properties")
            val geom = feat.getJSONObject("geometry")
            val coords = geom.getJSONArray("coordinates")
            val poligonlar = mutableListOf<List<Pair<Double, Double>>>()

            if (geom.optString("type") == "Polygon") {
                poligonlar.add(ringToLatLon(coords.getJSONArray(0)))
            } else {
                for (p in 0 until coords.length()) {
                    poligonlar.add(ringToLatLon(coords.getJSONArray(p).getJSONArray(0)))
                }
            }

            liste.add(
                MahalleSinir(
                    ad = props.optString("AD", "Bilinmiyor").trim(),
                    tur = props.optString("TUR", "").trim(),
                    turDetay = props.optString("TUR_DETAY", "").trim(),
                    kimlikNo = props.optString("KIMLIKNO", "").trim(),
                    mahId = props.optString("MAH_ID", "").trim(),
                    poligonlar = poligonlar
                )
            )
        }
        cache = liste
        return liste
    }

    private fun normalize(metin: String): String {
        return metin
            .lowercase(trLocale)
            .replace("ç", "c")
            .replace("ğ", "g")
            .replace("ı", "i")
            .replace("ö", "o")
            .replace("ş", "s")
            .replace("ü", "u")
            .replace("i\u0307", "i")
            .replace(Regex("\\b(mahallesi|mahalle|mah\\.?|mh\\.?)\\b"), "")
            .replace(Regex("\\b(kahramanmaras|dulkadiroglu|ilcesi|ilce)\\b"), "")
            .replace(Regex("[^a-z0-9]"), "")
    }

    fun isimleAra(context: Context, aranan: String): MahalleSinir? {
        val normAranan = normalize(aranan)
        if (normAranan.isEmpty()) return null
        val liste = yukle(context)
        return liste.firstOrNull { normalize(it.ad) == normAranan }
            ?: liste.firstOrNull { normalize(it.ad).startsWith(normAranan) }
            ?: if (normAranan.length >= 3) {
                liste.filter {
                    val normAd = normalize(it.ad)
                    normAd.contains(normAranan) || normAranan.contains(normAd)
                }.minByOrNull { kotlin.math.abs(normalize(it.ad).length - normAranan.length) }
            } else null
    }

    private fun ringToLatLon(ring: JSONArray): List<Pair<Double, Double>> {
        val out = ArrayList<Pair<Double, Double>>(ring.length())
        for (j in 0 until ring.length()) {
            val pt = ring.getJSONArray(j)
            out.add(pt.getDouble(1) to pt.getDouble(0))
        }
        return out
    }

    fun mahalleBul(lat: Double, lon: Double, liste: List<MahalleSinir>): MahalleSinir? {
        return liste.firstOrNull { mah ->
            mah.poligonlar.any { pointInPolygon(lat, lon, it) }
        }
    }

    private fun pointInPolygon(lat: Double, lon: Double, poly: List<Pair<Double, Double>>): Boolean {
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
