package tr.com.fsconnect.ilaclama

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class MahalleSinir(
    val ad: String,
    val tur: String,        // "MERKEZ" veya "KIRSAL"
    val turDetay: String,
    val kimlikNo: String,
    val mahId: String,
    val poligonlar: List<List<Pair<Double, Double>>> // (lat, lon)
)

object MahalleRepo {
    fun yukle(
        context: Context,
        assetName: String = "dulkadiroglu_mahalleler.geojson"
    ): List<MahalleSinir> {
        val jsonText = context.assets.open(assetName).bufferedReader().use { it.readText() }
        val features = JSONObject(jsonText).getJSONArray("features")
        val liste = ArrayList<MahalleSinir>(features.length())

        for (i in 0 until features.length()) {
            val feat = features.getJSONObject(i)
            val props = feat.getJSONObject("properties")
            val geom = feat.getJSONObject("geometry")
            val coords = geom.getJSONArray("coordinates")
            val poligonlar = mutableListOf<List<Pair<Double, Double>>>()

            if (geom.getString("type") == "Polygon") {
                poligonlar.add(ringToLatLon(coords.getJSONArray(0)))
            } else {
                for (p in 0 until coords.length()) {
                    poligonlar.add(ringToLatLon(coords.getJSONArray(p).getJSONArray(0)))
                }
            }

            liste.add(
                MahalleSinir(
                    ad = props.optString("AD", "Bilinmiyor"),
                    tur = props.optString("TUR", ""),
                    turDetay = props.optString("TUR_DETAY", ""),
                    kimlikNo = props.optString("KIMLIKNO", ""),
                    mahId = props.optString("MAH_ID", ""),
                    poligonlar = poligonlar
                )
            )
        }
        return liste
    }

    private fun ringToLatLon(ring: JSONArray): List<Pair<Double, Double>> {
        val out = ArrayList<Pair<Double, Double>>(ring.length())
        for (j in 0 until ring.length()) {
            val pt = ring.getJSONArray(j)
            out.add(pt.getDouble(1) to pt.getDouble(0)) // lat, lon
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
