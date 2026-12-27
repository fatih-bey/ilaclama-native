package tr.com.fsconnect.ilaclama

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

private const val VERSION_JSON_URL = "https://fsconnect.com.tr/ilaclama/version.json"

@Composable
fun AutoUpdateDialog(context: Context) {
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val info = checkForUpdate(context)
        if (info != null) updateInfo = info
    }

    val info = updateInfo ?: return

    AlertDialog(
        onDismissRequest = { if (!isDownloading) updateInfo = null },
        title = { Text("Yeni Sürüm Bulundu (v${info.versionName})") },
        text = {
            Text(
                when {
                    isDownloading -> "Güncelleme indiriliyor, lütfen bekleyin..."
                    errorText != null -> errorText!!
                    else -> if (info.notes.isNotBlank()) info.notes else "Yeni bir güncelleme mevcut."
                }
            )
        },
        confirmButton = {
            TextButton(
                enabled = !isDownloading,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        !context.packageManager.canRequestPackageInstalls()
                    ) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                        return@TextButton
                    }
                    isDownloading = true
                    errorText = null
                    scope.launch {
                        val ok = downloadAndInstallApk(context, info.apkUrl)
                        isDownloading = false
                        if (!ok) errorText = "İndirme başarısız oldu. İnternet bağlantısını kontrol edin."
                    }
                }
            ) {
                Text(if (isDownloading) "İndiriliyor..." else "Güncelle")
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(onClick = { updateInfo = null }) {
                    Text("Sonra")
                }
            }
        }
    )
}

private suspend fun checkForUpdate(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
    try {
        val conn = (URL("$VERSION_JSON_URL?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
        }
        if (conn.responseCode != 200) return@withContext null
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val remoteCode = json.optInt("versionCode", 0)
        val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val currentCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pInfo.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION") pInfo.versionCode
        }
        if (remoteCode > currentCode) {
            UpdateInfo(
                versionCode = remoteCode,
                versionName = json.optString("versionName", remoteCode.toString()),
                apkUrl = json.optString("apkUrl"),
                notes = json.optString("notes", "")
            )
        } else null
    } catch (_: Exception) {
        null
    }
}

private suspend fun downloadAndInstallApk(context: Context, apkUrl: String): Boolean = withContext(Dispatchers.IO) {
    try {
        val apkFile = File(context.cacheDir, "ilaclama-update.apk")
        val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 30000
            instanceFollowRedirects = true
        }
        if (conn.responseCode != 200) return@withContext false
        conn.inputStream.use { input ->
            apkFile.outputStream().use { output -> input.copyTo(output) }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(intent)
        }
        true
    } catch (_: Exception) {
        false
    }
}
