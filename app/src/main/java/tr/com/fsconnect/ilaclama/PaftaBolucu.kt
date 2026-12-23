package tr.com.fsconnect.ilaclama

import org.maplibre.android.geometry.LatLng
import kotlin.math.cos

object PaftaBolucu {
    fun paftalaraBol(noktalar: List<LatLng>, paftaSayisi: Int): List<List<LatLng>> {
        if (noktalar.size < 3 || paftaSayisi < 2) return listOf(noktalar)
        val minLat = noktalar.minOf { it.latitude }
        val maxLat = noktalar.maxOf { it.latitude }
        val minLng = noktalar.minOf { it.longitude }
        val maxLng = noktalar.maxOf { it.longitude }
        val dikeyBol = (maxLng - minLng) * cos(Math.toRadians((minLat + maxLat) / 2.0)) >= (maxLat - minLat)

        return (0 until paftaSayisi).map { i ->
            val o1 = i.toDouble() / paftaSayisi
            val o2 = (i + 1).toDouble() / paftaSayisi
            if (dikeyBol) {
                val x1 = minLng + (maxLng - minLng) * o1
                val x2 = minLng + (maxLng - minLng) * o2
                listOf(LatLng(minLat, x1), LatLng(minLat, x2), LatLng(maxLat, x2), LatLng(maxLat, x1), LatLng(minLat, x1))
            } else {
                val y1 = minLat + (maxLat - minLat) * o1
                val y2 = minLat + (maxLat - minLat) * o2
                listOf(LatLng(y1, minLng), LatLng(y1, maxLng), LatLng(y2, maxLng), LatLng(y2, minLng), LatLng(y1, minLng))
            }
        }
    }

    fun enUygunBaslangic(pafta: List<LatLng>, mevcutKonum: LatLng): LatLng =
        pafta.minByOrNull { mevcutKonum.distanceTo(it) } ?: mevcutKonum
}
