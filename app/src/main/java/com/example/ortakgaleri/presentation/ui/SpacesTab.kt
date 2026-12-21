package com.example.ortakgaleri.presentation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ortakgaleri.domain.model.Event
import com.example.ortakgaleri.domain.model.Space

@Composable
fun SpacesTab(
    spaces: List<Space>,
    selectedSpaceId: String?,
    onSelectSpace: (String) -> Unit,
    onCreateFolder: (name: String, temp72h: Boolean) -> Unit,
    onCreateEvent: (name: String, startsInHours: Long, durationHours: Long, temp72h: Boolean) -> Unit,
    onJoinByCode: (code: String, guestName: String) -> Unit
) {
    var showFolderDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var joinCode by remember { mutableStateOf("") }
    var guestName by remember { mutableStateOf("Misafir") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("6 Haneli Kod ile Misafir Katılımı (Abstract Factory)", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.take(6) },
                            label = { Text("Kod (ör. 202601)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = guestName,
                            onValueChange = { guestName = it },
                            label = { Text("Adın") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onJoinByCode(joinCode, guestName) }) {
                            Text("Katıl")
                        }
                        OutlinedButton(onClick = { showFolderDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text(" Klasör")
                        }
                        OutlinedButton(onClick = { showEventDialog = true }) {
                            Icon(Icons.Default.Event, contentDescription = null)
                            Text(" Etkinlik")
                        }
                    }
                }
            }
        }

        items(spaces, key = { it.id }) { space ->
            val isSelected = space.id == selectedSpaceId
            val totalCount = space.rootAlbum.mediaCount()
            val totalMb = String.format("%.1f MB", space.rootAlbum.totalSizeBytes() / 1_000_000.0)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSpace(space.id) },
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = if (space is Event) Icons.Default.Event else Icons.Default.Folder,
                                contentDescription = null
                            )
                            Text(space.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("Kod: ${space.joinCode}", style = MaterialTheme.typography.labelLarge)
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Composite: $totalCount medya • $totalMb | Politika: ${space.storagePolicy.displayName}",
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (space is Event) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(
                                onClick = { onSelectSpace(space.id) },
                                label = { Text("State: ${space.state.name}") }
                            )
                            AssistChip(
                                onClick = { onSelectSpace(space.id) },
                                label = {
                                    Text(
                                        "Yükle:${if (space.state.canUpload()) "Açık" else "Kapalı"} • İndir:${if (space.state.canDownload()) "Açık" else "Kapalı"}"
                                    )
                                }
                            )
                        }
                        Text(space.state.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    if (showFolderDialog) {
        var name by remember { mutableStateOf("") }
        var temp72 by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("Yeni Klasör (SpaceFactory)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Klasör Adı") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = temp72, onCheckedChange = { temp72 = it })
                        Text("72 Saat Geçici Depolama (Strategy)")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateFolder(name, temp72)
                    showFolderDialog = false
                }) { Text("Oluştur") }
            },
            dismissButton = {
                TextButton(onClick = { showFolderDialog = false }) { Text("İptal") }
            }
        )
    }

    if (showEventDialog) {
        var name by remember { mutableStateOf("") }
        var startsIn by remember { mutableStateOf("0") }
        var duration by remember { mutableStateOf("6") }
        var temp72 by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showEventDialog = false },
            title = { Text("Yeni Etkinlik (EventBuilder)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Etkinlik Adı") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = startsIn,
                        onValueChange = { startsIn = it.filter(Char::isDigit) },
                        label = { Text("Kaç saat sonra başlasın? (0 = şimdi)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it.filter(Char::isDigit) },
                        label = { Text("Süre (saat)") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = temp72, onCheckedChange = { temp72 = it })
                        Text("72 Saat Geçici Depolama (Strategy)")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateEvent(
                        name,
                        startsIn.toLongOrNull() ?: 0L,
                        duration.toLongOrNull() ?: 4L,
                        temp72
                    )
                    showEventDialog = false
                }) { Text("Oluştur") }
            },
            dismissButton = {
                TextButton(onClick = { showEventDialog = false }) { Text("İptal") }
            }
        )
    }
}
