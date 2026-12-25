package tr.com.fsconnect.ilaclama

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun MahalleSecimDialog(
    mahalleler: List<MahalleSinir>,
    onDismiss: () -> Unit,
    onSec: (MahalleSinir) -> Unit
) {
    var seciliTur by remember { mutableStateOf("MERKEZ") }
    var aramaMetni by remember { mutableStateOf("") }

    val filtreli = remember(mahalleler, seciliTur, aramaMetni) {
        mahalleler
            .filter { it.tur.equals(seciliTur, ignoreCase = true) }
            .filter { aramaMetni.isBlank() || it.ad.contains(aramaMetni, ignoreCase = true) }
            .sortedBy { it.ad }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mahalle Seç (${filtreli.size})") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(selectedTabIndex = if (seciliTur == "MERKEZ") 0 else 1) {
                    Tab(
                        selected = seciliTur == "MERKEZ",
                        onClick = { seciliTur = "MERKEZ" },
                        text = { Text("Merkez") }
                    )
                    Tab(
                        selected = seciliTur == "KIRSAL",
                        onClick = { seciliTur = "KIRSAL" },
                        text = { Text("Kırsal") }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = aramaMetni,
                    onValueChange = { aramaMetni = it },
                    placeholder = { Text("Mahalle ara...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(filtreli, key = { it.mahId.ifEmpty { it.ad } }) { mah ->
                        ListItem(
                            headlineContent = { Text(mah.ad) },
                            supportingContent = if (mah.turDetay.isNotBlank()) {
                                { Text(mah.turDetay) }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSec(mah) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Kapat")
            }
        }
    )
}
