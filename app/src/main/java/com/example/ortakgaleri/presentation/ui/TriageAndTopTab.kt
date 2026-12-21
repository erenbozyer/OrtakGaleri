package com.example.ortakgaleri.presentation.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ortakgaleri.domain.command.CommandEntry
import com.example.ortakgaleri.domain.command.CommandStatus
import com.example.ortakgaleri.domain.model.MediaItem
import com.example.ortakgaleri.domain.model.Space
import com.example.ortakgaleri.domain.strategy.EngagementScorer

@Composable
fun TriageAndTopTab(
    space: Space?,
    triageIndex: Int,
    commandEntries: List<CommandEntry>,
    selectedScorer: EngagementScorer,
    topTen: List<Pair<MediaItem, Int>>,
    onSkipTriage: () -> Unit,
    onQueueDownload: (MediaItem) -> Unit,
    onCancelCommand: (String) -> Unit,
    onRetryCommand: (String) -> Unit,
    onToggleScorer: () -> Unit
) {
    val allMedia = space?.rootAlbum?.flattenMedia().orEmpty()
    val currentTriage = if (allMedia.isNotEmpty()) allMedia[triageIndex % allMedia.size] else null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Hızlı Ayıklama (Command + Facade)", fontWeight = FontWeight.Bold)
                    if (currentTriage == null) {
                        Text("Seçili alanda ayıklanacak fotoğraf yok.")
                    } else {
                        Text(currentTriage.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${currentTriage.widthPx}x${currentTriage.heightPx} • ${String.format("%.1f MB", currentTriage.sizeBytes / 1_000_000.0)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onSkipTriage) { Text("Pas Geç") }
                            Button(onClick = { onQueueDownload(currentTriage) }) { Text("İndirme Kuyruğuna Al") }
                        }
                    }
                }
            }
        }

        item {
            Text("Transfer Kuyruğu (CommandQueue)", fontWeight = FontWeight.Bold)
        }

        if (commandEntries.isEmpty()) {
            item {
                Text("Henüz kuyruğa alınmış komut yok.", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            items(commandEntries, key = { it.id }) { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.title, fontWeight = FontWeight.SemiBold)
                            Text("${entry.kind} • ${entry.status.label}", style = MaterialTheme.typography.bodySmall)
                            if (entry.errorMessage != null) {
                                Text(entry.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        Row {
                            if (entry.status == CommandStatus.PENDING || entry.status == CommandStatus.RUNNING) {
                                TextButton(onClick = { onCancelCommand(entry.id) }) { Text("İptal") }
                            }
                            if (entry.status == CommandStatus.FAILED || entry.status == CommandStatus.CANCELLED) {
                                TextButton(onClick = { onRetryCommand(entry.id) }) { Text("Tekrar") }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("En İyi 10 (Strategy)", fontWeight = FontWeight.Bold)
                    Text("Aktif Formül: ${selectedScorer.displayName}", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = onToggleScorer) { Text("Strateji Değiştir") }
            }
        }

        items(topTen.withIndex().toList(), key = { it.value.first.id }) { indexed ->
            val rank = indexed.index + 1
            val (item, score) = indexed.value
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("#$rank  ${item.name}", fontWeight = FontWeight.SemiBold)
                        Text(
                            "İndirme: ${item.downloadCount} • Reaksiyon: ${item.reactions.size}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text("Puan: $score", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
