package tr.com.fsconnect.ilaclama

import android.location.Location
import org.maplibre.android.geometry.LatLng
import kotlin.math.*

data class SokakHedef(
    val ad: String,
    val konum: LatLng,
    var tamamlandi: Boolean = false
)

enum class PaftaAsama {
    BAYRAGA_GIDIS,
    SOKAK_ILACLAMA
}

data class PaftaDurum(
    val ad: String,
    val merkez: LatLng,
    val sokaklar: MutableList<SokakHedef> = mutableListOf(),
    var asama: PaftaAsama = PaftaAsama.BAYRAGA_GIDIS,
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

    fun paftalariSokaklarlaHazirla(
        merkezler: List<LatLng>,
        paftaSokaklari: List<List<SokakHedef>>,
        konus: (String) -> Unit
    ) {
        paftaListesi.clear()
        merkezler.forEachIndexed { idx, pt ->
            val sokakList = paftaSokaklari.getOrNull(idx)?.toMutableList() ?: mutableListOf()
            paftaListesi.add(
                PaftaDurum(
                    ad = "Pafta ${idx + 1}",
                    merkez = pt,
                    sokaklar = sokakList,
                    asama = PaftaAsama.BAYRAGA_GIDIS,
                    tamamlandi = false
                )
            )
        }
        aktifIndex = 0
        takipAktif = paftaListesi.isNotEmpty()
        if (takipAktif) {
            val ilkSokakSayisi = paftaListesi[0].sokaklar.size
            konus("Toplam ${paftaListesi.size} pafta hazır. ${paftaListesi[0].ad} başlangıç bayrağına yönelin. Bu paftada $ilkSokakSayisi sokak var.")
        }
    }

    fun konumGuncelle(
        yeniKonum: LatLng,
        aracYonDerece: Float?,
        konus: (String) -> Unit,
        durumGuncelle: (String) -> Unit
    ) {
        val sonIz = izNoktalari.lastOrNull()
        if (sonIz == null || mesafeMetre(sonIz, yeniKonum) >= 8.0) {
            izNoktalari.add(yeniKonum)
        }

        if (!takipAktif || paftaListesi.isEmpty() || aktifIndex >= paftaListesi.size) return

        val aktifPafta = paftaListesi[aktifIndex]
        val simdi = System.currentTimeMillis()

        if (aktifPafta.asama == PaftaAsama.BAYRAGA_GIDIS) {
            val mesafe = mesafeMetre(yeniKonum, aktifPafta.merkez)

            if (mesafe < 45.0) {
                if (aktifPafta.sokaklar.isNotEmpty()) {
                    aktifPafta.asama = PaftaAsama.SOKAK_ILACLAMA
                    val ilkSokak = enYakinKalanSokak(aktifPafta, yeniKonum)
                    val msg = "${aktifPafta.ad} başlangıç noktasına ulaşıldı. Şimdi ilk hedef: ${ilkSokak?.ad ?: "sokak"}."
                    durumGuncelle(msg)
                    konus(msg)
                    sonAnonsZamani = simdi
                    return
                } else {
                    sonrakiPaftayaGec(aktifPafta, konus, durumGuncelle)
                    return
                }
            }

            if (simdi - sonAnonsZamani > 15_000L) {
                sonAnonsZamani = simdi
                val yonMetin = yonCumlesi(yeniKonum, aktifPafta.merkez, aracYonDerece)
                val yuvarlak = ((mesafe / 10).toInt() * 10).coerceAtLeast(10)
                val msg = "${aktifPafta.ad} başlangıç bayrağına $yuvarlak metre, $yonMetin"
                durumGuncelle(msg)
                konus(msg)
            }
            return
        }

        val hedefSokak = enYakinKalanSokak(aktifPafta, yeniKonum)
        if (hedefSokak == null) {
            sonrakiPaftayaGec(aktifPafta, konus, durumGuncelle)
            return
        }

        val mesafe = mesafeMetre(yeniKonum, hedefSokak.konum)

        if (mesafe < 30.0) {
            hedefSokak.tamamlandi = true
            val siradaki = enYakinKalanSokak(aktifPafta, yeniKonum)
            if (siradaki != null) {
                val kalanSayi = aktifPafta.sokaklar.count { !it.tamamlandi }
                val yonMetin = yonCumlesi(yeniKonum, siradaki.konum, aracYonDerece)
                val msg = "${hedefSokak.ad} tamamlandı. Kalan $kalanSayi sokak. Sıradaki: ${siradaki.ad}, $yonMetin"
                durumGuncelle(msg)
                konus(msg)
                sonAnonsZamani = simdi
                return
            } else {
                sonrakiPaftayaGec(aktifPafta, konus, durumGuncelle)
                return
            }
        }

        if (simdi - sonAnonsZamani > 12_000L) {
            sonAnonsZamani = simdi
            val yonMetin = yonCumlesi(yeniKonum, hedefSokak.konum, aracYonDerece)
            val yuvarlak = ((mesafe / 10).toInt() * 10).coerceAtLeast(10)
            val msg = "${hedefSokak.ad} için $yuvarlak metre, $yonMetin"
            durumGuncelle(msg)
            konus(msg)
        }
    }

    private fun enYakinKalanSokak(pafta: PaftaDurum, konum: LatLng): SokakHedef? {
        return pafta.sokaklar
            .filter { !it.tamamlandi }
            .minByOrNull { mesafeMetre(konum, it.konum) }
    }

    private fun sonrakiPaftayaGec(
        bitenPafta: PaftaDurum,
        konus: (String) -> Unit,
        durumGuncelle: (String) -> Unit
    ) {
        bitenPafta.tamamlandi = true
        if (aktifIndex + 1 < paftaListesi.size) {
            aktifIndex++
            val sonraki = paftaListesi[aktifIndex]
            val msg = "${bitenPafta.ad} tamamlandı. Şimdi ${sonraki.ad} başlangıç bayrağına yönelin."
            durumGuncelle(msg)
            konus(msg)
            sonAnonsZamani = System.currentTimeMillis()
        } else {
            takipAktif = false
            val msg = "Tüm paftalar ve sokaklar tamamlandı. Mahalle bitti, geçmiş olsun."
            durumGuncelle(msg)
            konus(msg)
        }
    }

    private fun yonCumlesi(konum: LatLng, hedef: LatLng, aracYonDerece: Float?): String {
        return if (aracYonDerece != null) {
            when (yonTarifi(aracYonDerece, kerteriz(konum, hedef))) {
                "düz" -> "düz devam edin."
                "sağa" -> "sağa dönün."
                "sola" -> "sola dönün."
                else -> "U dönüşü yapın."
            }
        } else {
            "hedefe doğru ilerleyin."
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
