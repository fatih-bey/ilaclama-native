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
                        return@withContext AiKomutSonuc(
                            aksiyon = obj.optString("aksiyon", "rota_ciz"),
                            mahalle = obj.optString("mahalle").takeIf { it.isNotBlank() && it != "null" },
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

    private fun yerelCozumle(ham: String): AiKomutSonuc {
        val m = ham.lowercase()
            .replace(Regex("\\biki\\b"), "2")
            .replace(Regex("\\büç\\b|\\buc\\b"), "3")
            .replace(Regex("\\bdört\\b|\\bdort\\b"), "4")

        val paftaMatch = Regex("([2-4])\\s*pafta").find(m)
        if (paftaMatch != null) {
            return AiKomutSonuc(
                aksiyon = "bol_ve_baslat",
                mahalle = m.replace(Regex("([1-4])\\s*pafta\\w*"), "").trim().ifEmpty { null },
                paftaSayisi = paftaMatch.groupValues[1].toIntOrNull(),
                kaynak = "yerel"
            )
        }
        return AiKomutSonuc(aksiyon = "rota_ciz", mahalle = ham.trim(), kaynak = "yerel")
    }
}
