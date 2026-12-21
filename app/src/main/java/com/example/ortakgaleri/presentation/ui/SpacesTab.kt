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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.ortakgaleri.domain.model.UserSession

@Composable
fun SpacesTab(
    session: UserSession,
    spaces: List<Space>,
    onSelectSpace: (String) -> Unit,
    onCreateFolder: (name: String, temp72h: Boolean) -> Unit,
    onCreateEvent: (name: String, durationHours: Long, temp72h: Boolean) -> Unit,
    onDeleteSpace: (String) -> Unit,
    onJoinByCode: (String) -> Unit
) {
    var showFolderDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var spaceToDelete by remember { mutableStateOf<Space?>(null) }
    var joinCode by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            if (session.role.canManageFolders) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { showFolderDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(" Yeni Klasör")
                    }
                    OutlinedButton(onClick = { showEventDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Event, contentDescription = null)
                        Text(" Yeni Etkinlik")
                    }
                }
            } else {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.filter(Char::isDigit).take(6) },
                            label = { Text("6 Haneli Klasör Kodu") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            onJoinByCode(joinCode)
                            joinCode = ""
                        }) {
                            Text("Katıl")
                        }
                    }
                }
            }
        }

        if (spaces.isEmpty()) {
            item {
                Text(
                    if (session.role.canManageFolders) "Henüz klasör yok. Yukarıdan yeni klasör veya etkinlik oluşturabilirsiniz."
                    else "Henüz katıldığınız bir galeri yok. Yukarıya 6 haneli davet kodunu yazarak katılabilirsiniz.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(spaces, key = { it.id }) { space ->
                val count = space.rootAlbum.mediaCount()
                val sizeMb = String.format("%.1f MB", space.rootAlbum.totalSizeBytes() / 1_000_000.0)

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSpace(space.id) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (space is Event) Icons.Default.Event else Icons.Default.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(space.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "$count fotoğraf • $sizeMb • Kod: ${space.joinCode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    if (space is Event) "${space.storagePolicy.displayName} • ${space.state.name}"
                                    else space.storagePolicy.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        if (session.role.canManageFolders) {
                            IconButton(onClick = { spaceToDelete = space }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Klasörü Sil",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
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
            title = { Text("Yeni Klasör") },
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
                        Text("72 saat sonra otomatik silinsin")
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
        var duration by remember { mutableStateOf("12") }
        var temp72 by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showEventDialog = false },
            title = { Text("Yeni Etkinlik") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Etkinlik Adı") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it.filter(Char::isDigit) },
                        label = { Text("Etkinlik Süresi (Saat)") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = temp72, onCheckedChange = { temp72 = it })
                        Text("72 saat geçici depolama")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateEvent(name, duration.toLongOrNull() ?: 12L, temp72)
                    showEventDialog = false
                }) { Text("Oluştur") }
            },
            dismissButton = {
                TextButton(onClick = { showEventDialog = false }) { Text("İptal") }
            }
        )
    }

    if (spaceToDelete != null) {
        val target = spaceToDelete!!
        AlertDialog(
            onDismissRequest = { spaceToDelete = null },
            title = { Text("Klasörü Sil") },
            text = { Text("'${target.name}' klasörünü ve içindeki tüm fotoğrafları silmek istediğinize emin misiniz?") },
            confirmButton = {
                Button(onClick = {
                    onDeleteSpace(target.id)
                    spaceToDelete = null
                }) { Text("Sil") }
            },
            dismissButton = {
                TextButton(onClick = { spaceToDelete = null }) { Text("Vazgeç") }
            }
        )
    }
}
