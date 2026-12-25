package tr.com.fsconnect.ilaclama

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class VoiceEngine(private val context: Context) {
    private val prefs = context.getSharedPreferences("ilaclama_tts_prefs", Context.MODE_PRIVATE)

    val desteklenenSesler = listOf("Fola", "Leda", "Aoede", "Kore", "Callirrhoe", "Despina")

    var aktifSes: String
        get() = prefs.getString("aktif_ses", "Leda") ?: "Leda"
        set(value) {
            if (value in desteklenenSesler) {
                prefs.edit().putString("aktif_ses", value).apply()
            }
        }

    fun sesSec(yeniSes: String) {
        aktifSes = yeniSes
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(18000, TimeUnit.MILLISECONDS)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val istekSayaci = AtomicInteger(0)

    private val ttsUrl = "https://kumanda.fsconnect.com.tr/tts"
    private val token = "b10e0502ab92172d6c6f85256c320c5174d0e7a7195e8101"

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("tr", "TR"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setSpeechRate(0.95f)
            }
        }
    }

    suspend fun konus(metin: String, onDurum: (String) -> Unit = {}) {
        val buIstekId = istekSayaci.incrementAndGet()
        withContext(Dispatchers.Main) { durdur() }

        val vpsBasarili = withContext(Dispatchers.IO) {
            try {
                val json = JSONObject().apply {
                    put("metin", metin)
                    put("ses", aktifSes)
                }
                val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder()
                    .url(ttsUrl)
                    .addHeader("X-Kumanda-Token", token)
                    .post(body)
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (buIstekId != istekSayaci.get()) return@withContext true
                    if (!resp.isSuccessful) {
                        onDurum("VPS TTS HTTP ${resp.code}, cihaz sesine geçildi")
                        return@withContext false
                    }
                    val bytes = resp.body?.bytes() ?: return@withContext false
                    if (buIstekId != istekSayaci.get()) return@withContext true

                    val tempFile = File(context.cacheDir, "tts_son_$buIstekId.wav")
                    tempFile.writeBytes(bytes)

                    withContext(Dispatchers.Main) {
                        if (buIstekId != istekSayaci.get()) {
                            tempFile.delete()
                            return@withContext
                        }
                        durdur()
                        mediaPlayer = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                            setDataSource(tempFile.absolutePath)
                            setVolume(1.0f, 1.0f)
                            setOnCompletionListener {
                                try { it.release() } catch (_: Exception) {}
                                if (mediaPlayer === it) mediaPlayer = null
                                tempFile.delete()
                            }
                            prepare()
                            start()
                        }
                        onDurum("$aktifSes okuyor")
                    }
                    true
                }
            } catch (e: Exception) {
                if (buIstekId != istekSayaci.get()) return@withContext true
                onDurum("VPS ses hatası: ${e.javaClass.simpleName}, cihaz sesine geçildi")
                false
            }
        }

        if (!vpsBasarili && buIstekId == istekSayaci.get()) {
            withContext(Dispatchers.Main) {
                if (buIstekId != istekSayaci.get()) return@withContext
                durdur()
                if (ttsReady) {
                    tts?.speak(metin, TextToSpeech.QUEUE_FLUSH, null, "ilaclama_tts_$buIstekId")
                } else {
                    onDurum("Cihaz Türkçe TTS motoru hazır değil")
                }
            }
        }
    }

    fun durdur() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        try { tts?.stop() } catch (_: Exception) {}
    }

    fun kapat() {
        istekSayaci.incrementAndGet()
        durdur()
        tts?.shutdown()
    }
}
