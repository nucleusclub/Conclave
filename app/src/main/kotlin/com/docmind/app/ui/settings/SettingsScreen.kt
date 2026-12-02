package com.docmind.app.ui.settings

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onOcrToggle: (Boolean) -> Unit,
    onBatteryAwareToggle: (Boolean) -> Unit,
    onSemanticToggle: (Boolean) -> Unit,
    onSelectWatchedFolder: (Uri) -> Unit,
    onScanNow: () -> Unit,
    onReindexAll: () -> Unit,
    onRetryFailed: () -> Unit,
    onImportGgufModel: (Uri) -> Unit,
    onRemoveGgufModel: () -> Unit,
    onClearAllData: () -> Unit
) {
    val context = LocalContext.current
    var showConfirmClear by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onSelectWatchedFolder(uri)
        }
    }

    val ggufPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportGgufModel(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Index & Storage", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Indexed documents: ${uiState.indexedCount}", style = MaterialTheme.typography.bodyMedium)
                    Text("Pending / queued jobs: ${uiState.pendingCount}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Referenced PDFs size: ${Formatter.formatShortFileSize(context, uiState.totalIndexedFileBytes)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Local index DB size: ${Formatter.formatShortFileSize(context, uiState.databaseSizeBytes)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onReindexAll) {
                            Text("Reindex All")
                        }
                        OutlinedButton(onClick = onRetryFailed) {
                            Text("Retry Failed")
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Downloads / Folder Scanning", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = uiState.watchedFolderUri ?: "No folder selected. Pick Downloads or a PDF folder for incremental background scanning.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { folderPicker.launch(null) }) {
                            Text(if (uiState.watchedFolderUri == null) "Select Folder" else "Change Folder")
                        }
                        if (uiState.watchedFolderUri != null) {
                            Button(onClick = onScanNow) {
                                Text("Scan Now")
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Processing & Intelligence", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))

                    SettingSwitchRow(
                        title = "OCR for Scanned PDFs",
                        subtitle = "Offline ML Kit text recognition when embedded text is missing",
                        checked = uiState.ocrEnabled,
                        onCheckedChange = onOcrToggle
                    )

                    SettingSwitchRow(
                        title = "Battery-Aware Background Jobs",
                        subtitle = "Defer heavy indexing when battery is low",
                        checked = uiState.batteryAwareProcessing,
                        onCheckedChange = onBatteryAwareToggle
                    )

                    SettingSwitchRow(
                        title = "Semantic Search Embeddings",
                        subtitle = "Active engine: ${uiState.embeddingModelId}",
                        checked = uiState.semanticSearchEnabled,
                        onCheckedChange = onSemanticToggle
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Local LLM Model (Optional GGUF)", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (uiState.ggufModelName != null) {
                            "Installed: ${uiState.ggufModelName} (${Formatter.formatShortFileSize(context, uiState.ggufModelSizeBytes)})"
                        } else {
                            "No GGUF model imported. Grounded extractive synthesis runs with zero extra RAM."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (uiState.deviceSupportsSmallLlm) {
                            "Device RAM check: Ready for on-demand 1B–1.5B Q4 model"
                        } else {
                            "Device RAM check: Low available RAM (extractive synthesis recommended)"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    uiState.modelStatusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(msg, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { ggufPicker.launch(arrayOf("*/*")) }) {
                            Text("Import .gguf")
                        }
                        if (uiState.ggufModelName != null) {
                            OutlinedButton(onClick = onRemoveGgufModel) {
                                Text("Remove Model")
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Privacy", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "DocMind processes all PDFs, OCR, and embeddings locally on your device. Original files and filenames are never moved, renamed, or uploaded.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Button(
                onClick = { showConfirmClear = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Delete Indexed Data")
            }
        }
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            title = { Text("Delete all indexed data?") },
            text = { Text("This clears DocMind's local index only. Your original PDF files will not be deleted.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClear = false
                        onClearAllData()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
