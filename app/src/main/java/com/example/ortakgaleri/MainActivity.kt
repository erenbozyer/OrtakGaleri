package com.example.ortakgaleri

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ortakgaleri.presentation.MainViewModel
import com.example.ortakgaleri.presentation.theme.OrtakGaleriTheme
import com.example.ortakgaleri.presentation.ui.GalleryTab
import com.example.ortakgaleri.presentation.ui.LoginScreen
import com.example.ortakgaleri.presentation.ui.SpacesTab
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OrtakGaleriTheme {
                OrtakGaleriRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrtakGaleriRoot(viewModel: MainViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = state.session
    val selectedSpace = state.spaces.firstOrNull { it.id == state.selectedSpaceId }

    BackHandler(enabled = selectedSpace != null) {
        if (state.previewMedia != null) {
            viewModel.closePreview()
        } else if (selectedSpace != null) {
            val currentAlbum = selectedSpace.rootAlbum.findAlbum(state.selectedAlbumId ?: "")
            if (currentAlbum != null && currentAlbum.id != selectedSpace.rootAlbum.id) {
                viewModel.selectAlbum(currentAlbum.parentId ?: selectedSpace.rootAlbum.id)
            } else {
                viewModel.backToSpaces()
            }
        }
    }

    Scaffold(
        topBar = {
            if (session != null) {
                TopAppBar(
                    title = {
                        Column {
                            Text("Synchron Ortak Galeri", fontWeight = FontWeight.Bold)
                            Text(
                                "${session.displayName} • ${session.role.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = viewModel::refreshSpaces) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Yenile"
                            )
                        }
                        IconButton(onClick = viewModel::logout) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Çıkış Yap"
                            )
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.statusMessage != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.isError) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            state.statusMessage.orEmpty(),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = viewModel::dismissMessage) { Text("Tamam") }
                    }
                }
            }

            if (session == null) {
                LoginScreen(
                    onLoginAdmin = viewModel::loginAsAdmin,
                    onLoginGuest = viewModel::loginAsGuest
                )
            } else if (selectedSpace == null) {
                val visibleSpaces = if (session.role.canManageFolders) {
                    state.spaces
                } else {
                    state.spaces.filter { state.joinedSpaceIds.contains(it.id) }
                }
                SpacesTab(
                    session = session,
                    spaces = visibleSpaces,
                    onSelectSpace = viewModel::selectSpace,
                    onCreateFolder = viewModel::createFolder,
                    onCreateEvent = viewModel::createEvent,
                    onDeleteSpace = viewModel::deleteSpace,
                    onJoinByCode = viewModel::joinByCode
                )
            } else {
                GalleryTab(
                    session = session,
                    space = selectedSpace,
                    selectedAlbumId = state.selectedAlbumId,
                    isUploading = state.isUploading,
                    isDownloadingAll = state.isDownloadingAll,
                    pendingUpload = state.pendingUpload,
                    previewMedia = state.previewMedia,
                    onBackToSpaces = viewModel::backToSpaces,
                    onSelectAlbum = viewModel::selectAlbum,
                    onCreateSubAlbum = viewModel::createSubAlbum,
                    onPickDevicePhotos = viewModel::uploadDevicePhotos,
                    onConfirmPendingUpload = viewModel::confirmPendingUpload,
                    onDismissPendingUpload = viewModel::dismissPendingUpload,
                    onDownloadAll = viewModel::downloadAllInCurrentSpace,
                    onOpenPreview = viewModel::openPreview,
                    onClosePreview = viewModel::closePreview,
                    onDownloadSingle = viewModel::downloadSinglePhoto,
                    onAddReaction = viewModel::addReaction,
                    onDeleteMedia = viewModel::deleteMedia
                )
            }
        }
    }
}
