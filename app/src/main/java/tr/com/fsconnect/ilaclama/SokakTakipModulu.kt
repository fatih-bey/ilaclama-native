package tr.com.fsconnect.ilaclama

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import org.maplibre.android.geometry.LatLng

data class SokakKaydi(
    val id: String,
    val ad: String,
    val paftaNo: Int,
    val konum: LatLng,
    val tamamlandi: Boolean = false
)

@Composable
fun SokakTakipPaneli(
    sokaklar: List<SokakKaydi>,
    seciliPafta: Int?,
    onPaftaSec: (Int?) -> Unit,
    onDurumDegistir: (String) -> Unit,
    onSokagaGit: (SokakKaydi) -> Unit,
    onSesliOzet: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var acik by remember { mutableStateOf(false) }

    val filtreliListe = remember(sokaklar, seciliPafta) {
        if (seciliPafta == null) sokaklar else sokaklar.filter { it.paftaNo == seciliPafta }
    }
    val tamamlananSayi = filtreliListe.count { it.tamamlandi }
    val toplamSayi = filtreliListe.size
    val kalanSayi = toplamSayi - tamamlananSayi

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xEE111827), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Üst özet / aç-kapa çubuğu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { acik = !acik }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (seciliPafta == null) "Tüm Sokaklar" else "Pafta $seciliPafta Sokakları",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "$tamamlananSayi / $toplamSayi tamamlandı ($kalanSayi kaldı)",
                    color = if (kalanSayi == 0 && toplamSayi > 0) Color(0xFF4ADE80) else Color(0xFF94A3B8),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            IconButton(
                onClick = {
                    val mesaj = if (toplamSayi == 0) {
                        "Henüz takip edilecek sokak listesi yok."
                    } else if (kalanSayi == 0) {
                        "${if (seciliPafta == null) "Tüm" else "$seciliPafta numaralı paftadaki"} sokaklar tamamlandı."
                    } else {
                        "${if (seciliPafta == null) "Toplamda" else "$seciliPafta numaralı paftada"} $kalanSayi sokak kaldı."
                    }
                    onSesliOzet(mesaj)
                }
            ) {
                Icon(Icons.Default.VolumeUp, contentDescription = "Sesli Özet", tint = Color(0xFF38BDF8))
            }

            Icon(
                imageVector = if (acik) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                contentDescription = if (acik) "Listeyi Kapat" else "Listeyi Aç",
                tint = Color.White
            )
        }

        AnimatedVisibility(visible = acik) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Pafta filtre çipleri
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = seciliPafta == null,
                        onClick = { onPaftaSec(null) },
                        label = { Text("Tümü") }
                    )
                    (1..4).forEach { no ->
                        if (sokaklar.any { it.paftaNo == no }) {
                            FilterChip(
                                selected = seciliPafta == no,
                                onClick = { onPaftaSec(no) },
                                label = { Text("P$no") }
                            )
                        }
                    }
                }

                // İlerleme çubuğu
                LinearProgressIndicator(
                    progress = { if (toplamSayi == 0) 0f else tamamlananSayi.toFloat() / toplamSayi.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .padding(bottom = 4.dp),
                    color = Color(0xFF22C55E),
                    trackColor = Color(0xFF334155)
                )

                // Sokak listesi
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtreliListe, key = { it.id }) { sokak ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (sokak.tamamlandi) Color(0xFF14532D).copy(alpha = 0.45f) else Color(0xFF1E293B),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onDurumDegistir(sokak.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (sokak.tamamlandi) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (sokak.tamamlandi) Color(0xFF4ADE80) else Color(0xFF94A3B8)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sokak.ad,
                                    color = if (sokak.tamamlandi) Color(0xFFCBD5E1) else Color.White,
                                    textDecoration = if (sokak.tamamlandi) TextDecoration.LineThrough else TextDecoration.None
                                )
                                Text(
                                    text = "Pafta ${sokak.paftaNo}",
                                    color = Color(0xFF94A3B8),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            IconButton(onClick = { onSokagaGit(sokak) }) {
                                Icon(Icons.Default.Navigation, contentDescription = "Sokağa Git", tint = Color(0xFF60A5FA))
                            }
                        }
                    }
                }
            }
        }
    }
}
