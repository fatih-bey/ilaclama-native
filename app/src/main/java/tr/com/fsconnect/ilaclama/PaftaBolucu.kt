package tr.com.fsconnect.ilaclama

import org.maplibre.android.geometry.LatLng
import kotlin.math.cos

object PaftaBolucu {
    fun paftalaraBol(
        noktalar: List<LatLng>,
        paftaSayisi: Int,
        mevcutKonum: LatLng? = null
    ): List<List<LatLng>> {
        if (noktalar.size < 3 || paftaSayisi < 2) return listOf(noktalar)

        val poligon = if (noktalar.size > 3 && noktalar.first() == noktalar.last()) {
            noktalar.dropLast(1)
        } else {
            noktalar
        }

        val minLat = poligon.minOf { it.latitude }
        val maxLat = poligon.maxOf { it.latitude }
        val minLng = poligon.minOf { it.longitude }
        val maxLng = poligon.maxOf { it.longitude }
        val dikeyBol = (maxLng - minLng) * cos(Math.toRadians((minLat + maxLat) / 2.0)) >= (maxLat - minLat)

        val hamPaftalar = (0 until paftaSayisi).mapNotNull { i ->
            val o1 = i.toDouble() / paftaSayisi
            val o2 = (i + 1).toDouble() / paftaSayisi
            val kirpilmis = if (dikeyBol) {
                val x1 = minLng + (maxLng - minLng) * o1
                val x2 = minLng + (maxLng - minLng) * o2
                kirpX(poligon, x1, x2)
            } else {
                val y1 = minLat + (maxLat - minLat) * o1
                val y2 = minLat + (maxLat - minLat) * o2
                kirpY(poligon, y1, y2)
            }
            if (kirpilmis.size >= 3) kirpilmis + kirpilmis.first() else null
        }.ifEmpty { listOf(noktalar) }

        return if (mevcutKonum != null && hamPaftalar.size > 1) {
            enKisaRotayaSirala(hamPaftalar, mevcutKonum)
        } else {
            hamPaftalar
        }
    }

    /**
     * Mevcut konumdan başlayıp her adımda en yakın paftayı seçer (En Yakın Komşu / Greedy TSP).
     */
    fun enKisaRotayaSirala(paftalar: List<List<LatLng>>, baslangic: LatLng): List<List<LatLng>> {
        val kalan = paftalar.toMutableList()
        val sirali = mutableListOf<List<LatLng>>()
        var guncelNokta = baslangic

        while (kalan.isNotEmpty()) {
            val enYakin = kalan.minByOrNull { pafta ->
                pafta.minOf { guncelNokta.distanceTo(it) }
            } ?: break
            sirali.add(enYakin)
            kalan.remove(enYakin)
            // Sonraki pafta için bu paftanın merkezinden devam et
            guncelNokta = paftaMerkezi(enYakin)
        }
        return sirali
    }

    fun paftaMerkezi(pafta: List<LatLng>): LatLng {
        val pts = if (pafta.size > 1 && pafta.first() == pafta.last()) pafta.dropLast(1) else pafta
        val avgLat = pts.map { it.latitude }.average()
        val avgLng = pts.map { it.longitude }.average()
        return LatLng(avgLat, avgLng)
    }

    fun enUygunBaslangic(pafta: List<LatLng>, mevcutKonum: LatLng): LatLng =
        pafta.minByOrNull { mevcutKonum.distanceTo(it) } ?: mevcutKonum

    private fun kirpX(poly: List<LatLng>, minX: Double, maxX: Double): List<LatLng> {
        val sol = kirpYariDuzlem(poly, { it.longitude >= minX }) { a, b ->
            val t = (minX - a.longitude) / (b.longitude - a.longitude)
            LatLng(a.latitude + t * (b.latitude - a.latitude), minX)
        }
        return kirpYariDuzlem(sol, { it.longitude <= maxX }) { a, b ->
            val t = (maxX - a.longitude) / (b.longitude - a.longitude)
            LatLng(a.latitude + t * (b.latitude - a.latitude), maxX)
        }
    }

    private fun kirpY(poly: List<LatLng>, minY: Double, maxY: Double): List<LatLng> {
        val alt = kirpYariDuzlem(poly, { it.latitude >= minY }) { a, b ->
            val t = (minY - a.latitude) / (b.latitude - a.latitude)
            LatLng(minY, a.longitude + t * (b.longitude - a.longitude))
        }
        return kirpYariDuzlem(alt, { it.latitude <= maxY }) { a, b ->
            val t = (maxY - a.latitude) / (b.latitude - a.latitude)
            LatLng(maxY, a.longitude + t * (b.longitude - a.longitude))
        }
    }

    private fun kirpYariDuzlem(
        poly: List<LatLng>,
        icerdeMi: (LatLng) -> Boolean,
        kesisim: (LatLng, LatLng) -> LatLng
    ): List<LatLng> {
        if (poly.isEmpty()) return emptyList()
        val sonuc = mutableListOf<LatLng>()
        var onceki = poly.last()
        var oncekiIcerde = icerdeMi(onceki)
        for (simdiki in poly) {
            val simdikiIcerde = icerdeMi(simdiki)
            if (simdikiIcerde) {
                if (!oncekiIcerde) sonuc.add(kesisim(onceki, simdiki))
                sonuc.add(simdiki)
            } else if (oncekiIcerde) {
                sonuc.add(kesisim(onceki, simdiki))
            }
            onceki = simdiki
            oncekiIcerde = simdikiIcerde
        }
        return sonuc
    }
}
