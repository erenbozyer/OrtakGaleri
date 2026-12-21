package com.example.ortakgaleri.presentation.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ortakgaleri.domain.model.Album
import com.example.ortakgaleri.domain.model.LocalPhoto
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.QualityIssue
import com.example.ortakgaleri.domain.model.ReactionFlyweightFactory
import com.example.ortakgaleri.domain.model.Space
import com.example.ortakgaleri.domain.model.UserSession

private val cardGradients = listOf(
    listOf(Color(0xFF1B4965), Color(0xFF62B6CB)),
    listOf(Color(0xFF264653), Color(0xFF2A9D8F)),
    listOf(Color(0xFF457B9D), Color(0xFFA8DADC)),
    listOf(Color(0xFF6D597A), Color(0xFFB56576))
)

@Composable
fun GalleryTab(
    session: UserSession,
    space: Space,
    selectedAlbumId: String?,
    isDownloadingAll: Boolean,
    pendingUpload: Pair<LocalPhoto, List<QualityIssue>>?,
    previewMedia: MediaItem?,
    getMediaBytes: (MediaItem) -> ByteArray?,
    onBackToSpaces: () -> Unit,
    onSelectAlbum: (String) -> Unit,
    onCreateSubAlbum: (String) -> Unit,
    onPickDevicePhoto: (Uri) -> Unit,
    onConfirmPendingUpload: () -> Unit,
    onDismissPendingUpload: () -> Unit,
    onDownloadAll: () -> Unit,
    onOpenPreview: (MediaItem) -> Unit,
    onClosePreview: () -> Unit,
    onDownloadSingle: (MediaItem) -> Unit,
    onAddReaction: (mediaId: String, code: String) -> Unit,
    onDeleteMedia: (mediaId: String) -> Unit
) {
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

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = {
                    if (currentAlbum.id != space.rootAlbum.id) {
                        onSelectAlbum(currentAlbum.parentId ?: space.rootAlbum.id)
                    } else {
                        onBackToSpaces()
                    }
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                }
                Column {
                    Text(
                        currentAlbum.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${space.rootAlbum.mediaCount()} fotoğraf • Kod: ${space.joinCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onDownloadAll,
                    enabled = !isDownloadingAll
                ) {
                    if (isDownloadingAll) {
                        CircularProgressIndicator(modifier = Modifier.height(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null)
                    }
                    Text(" Tümünü İndir")
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                Text(" Fotoğraf Yükle")
            }

            if (session.role.canManageFolders) {
                OutlinedButton(onClick = { showSubAlbumDialog = true }) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null)
                    Text(" Alt Albüm")
                }
            }
        }

        if (subAlbums.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                subAlbums.forEach { sub ->
                    AssistChip(
                        onClick = { onSelectAlbum(sub.id) },
                        leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
                        label = { Text("${sub.name} (${sub.mediaCount()})") }
                    )
                }
            }
        }

        if (mediaItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Bu albümde henüz fotoğraf yok.\nYukarıdan fotoğraf yükleyebilirsiniz.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(mediaItems, key = { it.id }) { media ->
                    PhotoGridCard(
                        media = media,
                        bytes = getMediaBytes(media),
                        onClick = { onOpenPreview(media) }
                    )
                }
            }
        }
    }

    if (showSubAlbumDialog) {
        var albumName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSubAlbumDialog = false },
            title = { Text("Yeni Alt Albüm") },
            text = {
                OutlinedTextField(
                    value = albumName,
                    onValueChange = { albumName = it },
                    label = { Text("Alt Albüm Adı") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateSubAlbum(albumName)
                    showSubAlbumDialog = false
                }) { Text("Oluştur") }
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
            title = { Text("Fotoğraf Uyarısı") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("'${photo.fileName}' için kalite uyarısı:")
                    issues.forEach { issue ->
                        Text("• ${issue.reason}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = onConfirmPendingUpload) { Text("Yine de Yükle") }
            },
            dismissButton = {
                TextButton(onClick = onDismissPendingUpload) { Text("Vazgeç") }
            }
        )
    }

    if (previewMedia != null) {
        val bytes = remember(previewMedia.id) { getMediaBytes(previewMedia) }
        val bitmap = remember(bytes) {
            bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        }
        AlertDialog(
            onDismissRequest = onClosePreview,
            title = { Text(previewMedia.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (previewMedia.originalUrl.startsWith("http")) {
                        AsyncImage(
                            model = previewMedia.originalUrl,
                            contentDescription = previewMedia.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = previewMedia.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Text(
                        "Yükleyen: ${previewMedia.uploaderDisplayName()}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${previewMedia.widthPx}x${previewMedia.heightPx} • ${String.format("%.1f MB", previewMedia.sizeBytes / 1_000_000.0)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (previewMedia.exifSummary.isNotEmpty()) {
                        previewMedia.exifSummary
                            .filterKeys { it != "Yükleyen" }
                            .forEach { (k, v) ->
                                Text("$k: $v", style = MaterialTheme.typography.bodySmall)
                            }
                    }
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
                Button(onClick = { onDownloadSingle(previewMedia) }) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Text(" İndir")
                }
            },
            dismissButton = {
                Row {
                    if (session.role.canDelete) {
                        TextButton(onClick = { onDeleteMedia(previewMedia.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                            Text(" Sil")
                        }
                    }
                    TextButton(onClick = onClosePreview) { Text("Kapat") }
                }
            }
        )
    }
}

@Composable
private fun PhotoGridCard(
    media: MediaItem,
    bytes: ByteArray?,
    onClick: () -> Unit
) {
    val bitmap = remember(media.id, bytes?.size) {
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    val gradient = cardGradients[(media.colorSeed.and(0x7fffffff)) % cardGradients.size]

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                if (media.thumbnailUrl.startsWith("http")) {
                    val previewUrl = if (media.thumbnailUrl.endsWith(".webp")) media.originalUrl else media.thumbnailUrl
                    AsyncImage(
                        model = previewUrl,
                        contentDescription = media.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = media.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(gradient)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    media.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Yükleyen: ${media.uploaderDisplayName()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (media.reactions.isNotEmpty()) {
                    val summary = media.reactions.groupingBy { it.type.emoji }.eachCount()
                        .entries.joinToString(" ") { "${it.key}${it.value}" }
                    Spacer(Modifier.height(2.dp))
                    Text(summary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
