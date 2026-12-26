package tr.com.fsconnect.ilaclama

import android.location.Location
import org.maplibre.android.geometry.LatLng
import kotlin.math.*

data class PaftaDurum(
    val ad: String,
    val merkez: LatLng,
    var tamamlandi: Boolean = false
)

object PaftaTakipMotoru {
    val izNoktalari = mutableListOf<LatLng>()
    val paftaListesi = mutableListOf<PaftaDurum>()
    var aktifIndex: Int = 0
        private set
    private var sonAnonsZamani: Long = 0L
    private var takipAktif: Boolean = false

    fun sifirla() {
        izNoktalari.clear()
        paftaListesi.clear()
        aktifIndex = 0
        sonAnonsZamani = 0L
        takipAktif = false
    }

    fun paftalariHazirla(merkezler: List<LatLng>, konus: (String) -> Unit) {
        paftaListesi.clear()
        merkezler.forEachIndexed { idx, pt ->
            paftaListesi.add(PaftaDurum(ad = "Pafta ${idx + 1}", merkez = pt, tamamlandi = false))
        }
        aktifIndex = 0
        takipAktif = paftaListesi.isNotEmpty()
        if (takipAktif) {
            konus("Toplam ${paftaListesi.size} pafta oluşturuldu. ${paftaListesi[0].ad} başlangıç bayrağına yönelin.")
        }
    }

    fun konumGuncelle(
        yeniKonum: LatLng,
        aracYonDerece: Float?,
        konus: (String) -> Unit,
        durumGuncelle: (String) -> Unit
    ) {
        // 1. İz bırakma (en az 8 metre hareket ettiyse iz ekle)
        val sonIz = izNoktalari.lastOrNull()
        if (sonIz == null || mesafeMetre(sonIz, yeniKonum) >= 8.0) {
            izNoktalari.add(yeniKonum)
        }

        if (!takipAktif || paftaListesi.isEmpty() || aktifIndex >= paftaListesi.size) return

        val aktifPafta = paftaListesi[aktifIndex]
        val mesafe = mesafeMetre(yeniKonum, aktifPafta.merkez)

        // 2. Pafta tamamlanma / geçiş kontrolü (hedef merkezine 45m yaklaşınca geç)
        if (!aktifPafta.tamamlandi && mesafe < 45.0) {
            aktifPafta.tamamlandi = true
            if (aktifIndex + 1 < paftaListesi.size) {
                aktifIndex++
                val sonraki = paftaListesi[aktifIndex]
                val msg = "${aktifPafta.ad} tamamlandı. ${sonraki.ad} hedefine geçiliyor."
                durumGuncelle(msg)
                konus(msg)
                sonAnonsZamani = System.currentTimeMillis()
                return
            } else {
                takipAktif = false
                val msg = "Tüm paftalar tamamlandı. Geçmiş olsun."
                durumGuncelle(msg)
                konus(msg)
                return
            }
        }

        // 3. Şoföre periyodik sesli yol tarifi (en az 18 saniyede bir)
        val simdi = System.currentTimeMillis()
        if (simdi - sonAnonsZamani > 18_000L) {
            sonAnonsZamani = simdi
            val yonMetin = if (aracYonDerece != null) {
                yonTarifi(aracYonDerece, kerteriz(yeniKonum, aktifPafta.merkez))
            } else {
                "hedefe doğru"
            }
            val yuvarlakMesafe = ((mesafe / 10).toInt() * 10).coerceAtLeast(10)
            val msg = "${aktifPafta.ad} başlangıç bayrağına ${yuvarlakMesafe} metre, $yonMetin devam edin."
            durumGuncelle(msg)
            konus(msg)
        }
    }

    fun mesafeMetre(a: LatLng, b: LatLng): Double {
        val res = FloatArray(1)
        Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, res)
        return res[0].toDouble()
    }

    private fun kerteriz(a: LatLng, b: LatLng): Float {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    private fun yonTarifi(aracYon: Float, hedefYon: Float): String {
        val fark = ((hedefYon - aracYon + 540f) % 360f) - 180f
        return when {
            fark in -25f..25f -> "düz"
            fark in 25f..110f -> "sağa"
            fark in -110f..-25f -> "sola"
            else -> "geriye doğru U dönüşü yaparak"
        }
    }
}
