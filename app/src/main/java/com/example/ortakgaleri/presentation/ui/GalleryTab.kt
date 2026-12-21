package com.example.ortakgaleri.presentation.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ortakgaleri.domain.model.Album
import com.example.ortakgaleri.domain.model.Event
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.QualityIssue
import com.example.ortakgaleri.domain.model.ReactionFlyweightFactory
import com.example.ortakgaleri.domain.model.Space

private val swatchColors = listOf(
    Color(0xFF264653),
    Color(0xFF2A9D8F),
    Color(0xFFE76F51),
    Color(0xFF457B9D),
    Color(0xFF6D597A),
    Color(0xFFB56576)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryTab(
    space: Space?,
    selectedAlbumId: String?,
    cachedMediaIds: Set<String>,
    lastUploadTrace: List<String>,
    pendingUpload: Pair<LocalPhoto, List<QualityIssue>>?,
    previewMedia: MediaItem?,
    previewOriginalBytesCount: Int?,
    onSelectAlbum: (String) -> Unit,
    onCreateSubAlbum: (String) -> Unit,
    onUploadSample: (lowRes: Boolean, duplicate: Boolean) -> Unit,
    onPickDevicePhoto: (android.net.Uri) -> Unit,
    onConfirmPendingUpload: (delayed: Boolean) -> Unit,
    onDismissPendingUpload: () -> Unit,
    onOpenPreview: (MediaItem) -> Unit,
    onClosePreview: () -> Unit,
    onDownloadOriginal: (MediaItem) -> Unit,
    onAddReaction: (mediaId: String, code: String) -> Unit,
    onDeleteMedia: (mediaId: String) -> Unit
) {
    if (space == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Önce Alanlar sekmesinden bir klasör veya etkinlik seç.")
        }
        return
    }

    val currentAlbum = space.rootAlbum.findAlbum(selectedAlbumId ?: space.rootAlbum.id) ?: space.rootAlbum
    val children = currentAlbum.children()
    val subAlbums = children.filterIsInstance<Album>()
    val mediaItems = children.filterIsInstance<MediaItem>()

    var showSubAlbumDialog by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickDevicePhoto(uri)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${space.name} / ${currentAlbum.name}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (currentAlbum.id != space.rootAlbum.id) {
                            TextButton(onClick = {
                                onSelectAlbum(currentAlbum.parentId ?: space.rootAlbum.id)
                            }) { Text("Üst Klasör") }
                        }
                    }

                    Text(
                        "Composite: bu albümde ${currentAlbum.mediaCount()} medya (${String.format("%.2f MB", currentAlbum.totalSizeBytes() / 1_000_000.0)})",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (space is Event) {
                        Text(
                            "EventState: ${space.state.name} • ${space.state.description}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { onUploadSample(false, false) }) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                            Text(" Örnek Foto")
                        }
                        OutlinedButton(onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Text("Galeriden Seç")
                        }
                        OutlinedButton(onClick = { onUploadSample(true, false) }) {
                            Text("Bulanık Test")
                        }
                        OutlinedButton(onClick = { onUploadSample(false, true) }) {
                            Text("Kopya Test")
                        }
                        OutlinedButton(onClick = { showSubAlbumDialog = true }) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null)
                            Text(" Alt Albüm")
                        }
                    }
                }
            }
        }

        if (lastUploadTrace.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Son Yükleme Decorator Zinciri:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        lastUploadTrace.forEach { step ->
                            Text("• $step", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (subAlbums.isNotEmpty()) {
            item {
                Text("Alt Albümler (Composite)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
            items(subAlbums, key = { it.id }) { sub ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectAlbum(sub.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                            Column {
                                Text(sub.name, fontWeight = FontWeight.SemiBold)
                                Text("${sub.mediaCount()} medya • ${String.format("%.1f MB", sub.totalSizeBytes() / 1_000_000.0)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Fotoğraflar (${mediaItems.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }

        if (mediaItems.isEmpty()) {
            item {
                Text("Bu albümde henüz fotoğraf yok veya süresi dolduğu için temizlendi.", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            items(mediaItems, key = { it.id }) { media ->
                val isCached = cachedMediaIds.contains(media.id)
                val color = swatchColors[(media.colorSeed.and(0x7fffffff)) % swatchColors.size]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPreview(media) }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .height(64.dp)
                                .fillMaxWidth(0.22f)
                                .background(color, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(media.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${media.widthPx}x${media.heightPx} • ${String.format("%.1f MB", media.sizeBytes / 1_000_000.0)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                if (isCached) "Proxy: Orijinal önbellekte" else "Proxy: Yalnızca Thumbnail yüklü",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCached) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                            if (media.reactions.isNotEmpty()) {
                                val summary = media.reactions.groupingBy { it.type.emoji }.eachCount()
                                    .entries.joinToString(" ") { "${it.key}${it.value}" }
                                Text(summary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSubAlbumDialog) {
        var albumName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSubAlbumDialog = false },
            title = { Text("Alt Albüm Ekle (Composite)") },
            text = {
                OutlinedTextField(
                    value = albumName,
                    onValueChange = { albumName = it },
                    label = { Text("Albüm Adı") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateSubAlbum(albumName)
                    showSubAlbumDialog = false
                }) { Text("Ekle") }
            },
            dismissButton = {
                TextButton(onClick = { showSubAlbumDialog = false }) { Text("İptal") }
            }
        )
    }

    if (pendingUpload != null) {
        val (photo, issues) = pendingUpload
        AlertDialog(
            onDismissRequest = onDismissPendingUpload,
            title = { Text("Kalite Filtresi Uyarısı (Strategy)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("'${photo.fileName}' için QualityCheck uyarı üretti:")
                    issues.forEach { issue ->
                        Text("• ${issue.reason}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onConfirmPendingUpload(true) }) { Text("10s Gecikmeli") }
                    Button(onClick = { onConfirmPendingUpload(false) }) { Text("Yine de Yükle") }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissPendingUpload) { Text("Vazgeç") }
            }
        )
    }

    if (previewMedia != null) {
        val isCached = cachedMediaIds.contains(previewMedia.id)
        AlertDialog(
            onDismissRequest = onClosePreview,
            title = { Text(previewMedia.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("URL (Thumb): ${previewMedia.thumbnailUrl}", style = MaterialTheme.typography.bodySmall)
                    Text("URL (Orijinal): ${previewMedia.originalUrl}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Proxy Durumu: ${if (isCached) "Orijinal önbellekte (hızlı erişim)" else "Henüz sadece önizleme"}",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (previewOriginalBytesCount != null) {
                        Text("Son indirilen boyut: $previewOriginalBytesCount B", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("İndirilme: ${previewMedia.downloadCount} • EXIF:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    previewMedia.exifSummary.forEach { (k, v) ->
                        Text("  $k: $v", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Reaksiyon Ekle (Flyweight):", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReactionFlyweightFactory.all().forEach { r ->
                            AssistChip(
                                onClick = { onAddReaction(previewMedia.id, r.code) },
                                label = { Text(r.emoji) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onDownloadOriginal(previewMedia) }) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Text(" Orijinali İndir")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { onDeleteMedia(previewMedia.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Text(" Sil")
                    }
                    TextButton(onClick = onClosePreview) { Text("Kapat") }
                }
            }
        )
    }
}
