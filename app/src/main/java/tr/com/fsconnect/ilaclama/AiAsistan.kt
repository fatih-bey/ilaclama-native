package tr.com.fsconnect.ilaclama

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiKomutSonuc(
    val aksiyon: String,
    val mahalle: String? = null,
    val paftaSayisi: Int? = null,
    val secilenPaftaNo: Int? = null,
    val kaynak: String = "yerel"
)

object AiAsistan {
    private val client = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(3500, TimeUnit.MILLISECONDS)
        .build()

    private const val API_URL = "https://kumanda.fsconnect.com.tr/ai_komut"
    private const val TOKEN = "b10e0502ab92172d6c6f85256c320c5174d0e7a7195e8101"

    suspend fun akilliCozumle(metin: String): AiKomutSonuc {
        withContext(Dispatchers.IO) {
            try {
                val json = JSONObject().put("metin", metin)
                val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder()
                    .url(API_URL)
                    .addHeader("X-Kumanda-Token", TOKEN)
                    .post(body)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = JSONObject(resp.body?.string() ?: "{}")
                        val mahalleHam = obj.optString("mahalle").takeIf { it.isNotBlank() && it != "null" }
                        return@withContext AiKomutSonuc(
                            aksiyon = obj.optString("aksiyon", "rota_ciz"),
                            mahalle = mahalleHam?.let { mahalleTemizle(it) },
                            paftaSayisi = if (obj.isNull("pafta_sayisi")) null else obj.optInt("pafta_sayisi"),
                            secilenPaftaNo = if (obj.isNull("secilen_pafta_no")) null else obj.optInt("secilen_pafta_no"),
                            kaynak = "Gemini VPS"
                        )
                    }
                }
            } catch (_: Exception) {}
            null
        }?.let { return it }

        return yerelCozumle(metin)
    }

    private fun mahalleTemizle(ham: String): String {
        return ham
            .replace(Regex("(?i)['’]?(i|ı|u|ü|yi|yı|yu|yü|ye|ya|e|a)\\b(?=\\s*(2|3|4|iki|üç|dört|pafta|böl|bol))"), "")
            .replace(
                Regex("(?i)\\b(mahallesi|mahalle|mah\\.?|paftaya|paftalara|pafta|bölün|böl|bol|ayır|ayir|ilaçla|ilacla|git|göster|goster|çiz|ciz|başlat|baslat|lütfen|lutfen|ve|ile|ikiye|üçe|dörde|2'ye|3'e|4'e|iki|üç|uc|dört|dort|[1-4])\\b"),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun yerelCozumle(ham: String): AiKomutSonuc {
        val m = ham.lowercase()
            .replace(Regex("\\biki(ye)?\\b"), "2")
            .replace(Regex("\\büç(e)?\\b|\\buc(e)?\\b"), "3")
            .replace(Regex("\\bdört\\b|\\bdort\\b|\\bdörde\\b"), "4")

        val paftaMatch = Regex("([2-4])\\s*(pafta|'ye|'e|ye|e)?\\s*(böl|bol|bölün|ayır|pafta)").find(m)
            ?: Regex("\\b([2-4])\\b").find(m)

        val temiz = mahalleTemizle(ham).ifEmpty { null }

        if (paftaMatch != null) {
            return AiKomutSonuc(
                aksiyon = "bol_ve_baslat",
                mahalle = temiz,
                paftaSayisi = paftaMatch.groupValues[1].toIntOrNull(),
                kaynak = "yerel"
            )
        }
        return AiKomutSonuc(aksiyon = "rota_ciz", mahalle = temiz, kaynak = "yerel")
    }
}
