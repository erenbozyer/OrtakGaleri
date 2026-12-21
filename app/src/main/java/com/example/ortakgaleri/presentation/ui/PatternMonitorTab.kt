package com.example.ortakgaleri.presentation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ortakgaleri.domain.log.PatternLogEntry

@Composable
fun PatternMonitorTab(
    backendProvider: String,
    logs: List<PatternLogEntry>,
    onClearLogs: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Tasarım Kalıpları Canlı Monitörü", fontWeight = FontWeight.Bold)
                    Text("Backend: $backendProvider", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Composite (GalleryNode) • State (EventState) • Strategy (StoragePolicy, QualityCheck, EngagementScorer) • Decorator (Upload hattı) • Proxy (AccessControl + OriginalMedia) • Observer (FolderChannel) • Command (CommandQueue) • Abstract Factory (BackendFactory) • Builder/Factory • Flyweight • Facade",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Çalışan Kalıp İzleri (${logs.size})", fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onClearLogs) { Text("Temizle") }
            }
        }

        items(logs, key = { it.id }) { log ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(onClick = {}, label = { Text(log.patternName) })
                        Text(log.component, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(log.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
