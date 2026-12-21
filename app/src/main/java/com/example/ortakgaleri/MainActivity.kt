package com.example.ortakgaleri

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ortakgaleri.domain.model.Role
import com.example.ortakgaleri.presentation.MainViewModel
import com.example.ortakgaleri.presentation.theme.OrtakGaleriTheme
import com.example.ortakgaleri.presentation.ui.GalleryTab
import com.example.ortakgaleri.presentation.ui.PatternMonitorTab
import com.example.ortakgaleri.presentation.ui.SpacesTab
import com.example.ortakgaleri.presentation.ui.TriageAndTopTab
import dagger.hilt.android.AndroidEntryPoint
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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

@Composable
private fun OrtakGaleriRoot(viewModel: MainViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tabIndex by remember { mutableIntStateOf(0) }
    val selectedSpace = state.spaces.firstOrNull { it.id == state.selectedSpaceId }
    val timeText = remember(state.currentNow) {
        DateTimeFormatter.ofPattern("dd MMM HH:mm")
            .withZone(ZoneId.of("UTC"))
            .format(state.currentNow)
    }

    Scaffold(
        topBar = {
            Surface(tonalElevation = 3.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ortak Galeri", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Saat: $timeText UTC", style = MaterialTheme.typography.labelMedium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Role.entries.forEach { role ->
                            FilterChip(
                                selected = state.session.role == role,
                                onClick = { viewModel.switchRole(role) },
                                label = { Text(role.displayName) }
                            )
                        }
                        SmallFloatingActionButton(onClick = { viewModel.advanceClockHours(12) }) {
                            Text("+12s", modifier = Modifier.padding(horizontal = 6.dp))
                        }
                        SmallFloatingActionButton(onClick = { viewModel.advanceClockHours(72) }) {
                            Text("+72s", modifier = Modifier.padding(horizontal = 6.dp))
                        }
                        TextButton(onClick = { viewModel.resetClock() }) { Text("Sıfırla") }
                    }

                    if (state.bannerMessage != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (state.isErrorBanner) MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    state.bannerMessage.orEmpty(),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(onClick = viewModel::dismissBanner) { Text("Tamam") }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    icon = { Icon(Icons.Default.Folder, contentDescription = null) },
                    label = { Text("Alanlar") }
                )
                NavigationBarItem(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    icon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) },
                    label = { Text("Galeri") }
                )
                NavigationBarItem(
                    selected = tabIndex == 2,
                    onClick = { tabIndex = 2 },
                    icon = { Icon(Icons.Default.Star, contentDescription = null) },
                    label = { Text("Ayıklama") }
                )
                NavigationBarItem(
                    selected = tabIndex == 3,
                    onClick = { tabIndex = 3 },
                    icon = { Icon(Icons.Default.Assessment, contentDescription = null) },
                    label = { Text("Kalıplar") }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (tabIndex) {
                0 -> SpacesTab(
                    spaces = state.spaces,
                    selectedSpaceId = state.selectedSpaceId,
                    onSelectSpace = {
                        viewModel.selectSpace(it)
                        tabIndex = 1
                    },
                    onCreateFolder = viewModel::createFolder,
                    onCreateEvent = viewModel::createEvent,
                    onJoinByCode = { code, name ->
                        viewModel.joinByCode(code, name)
                    }
                )
                1 -> GalleryTab(
                    space = selectedSpace,
                    selectedAlbumId = state.selectedAlbumId,
                    cachedMediaIds = state.cachedMediaIds,
                    lastUploadTrace = state.lastUploadTrace,
                    pendingUpload = state.pendingUpload,
                    previewMedia = state.previewMedia,
                    previewOriginalBytesCount = state.previewOriginalBytesCount,
                    onSelectAlbum = viewModel::selectAlbum,
                    onCreateSubAlbum = viewModel::createSubAlbum,
                    onUploadSample = viewModel::prepareSampleUpload,
                    onPickDevicePhoto = viewModel::prepareDevicePhotoUpload,
                    onConfirmPendingUpload = viewModel::confirmPendingUpload,
                    onDismissPendingUpload = viewModel::dismissPendingUpload,
                    onOpenPreview = viewModel::openMediaPreview,
                    onClosePreview = viewModel::closeMediaPreview,
                    onDownloadOriginal = viewModel::downloadOriginalNow,
                    onAddReaction = viewModel::addReaction,
                    onDeleteMedia = viewModel::deleteMedia
                )
                2 -> TriageAndTopTab(
                    space = selectedSpace,
                    triageIndex = state.triageIndex,
                    commandEntries = state.commandEntries,
                    selectedScorer = state.selectedScorer,
                    topTen = state.topTen,
                    onSkipTriage = viewModel::nextTriageItem,
                    onQueueDownload = viewModel::enqueueTriageDownload,
                    onCancelCommand = viewModel::cancelCommand,
                    onRetryCommand = viewModel::retryCommand,
                    onToggleScorer = viewModel::toggleScorer
                )
                3 -> PatternMonitorTab(
                    backendProvider = state.backendProvider,
                    logs = state.patternLogs,
                    onClearLogs = viewModel::clearLogs
                )
            }
        }
    }
}
