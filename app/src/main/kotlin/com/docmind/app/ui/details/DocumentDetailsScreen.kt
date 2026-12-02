package com.docmind.app.ui.details

import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocumentDetailsScreen(
    uiState: DocumentDetailsUiState,
    onBack: () -> Unit,
    onDeleteIndex: () -> Unit
) {
    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) {
            onBack()
        }
    }

    val context = LocalContext.current
    val document = uiState.document

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(document?.title ?: "Document Details", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (document != null) {
                        IconButton(onClick = onDeleteIndex) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove from index")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        if (document == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Original file: ${document.originalFilename}", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Categories: ${document.categories.joinToString(", ") { it.displayName }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        document.organization?.let { org ->
                            Text("Organization: $org", style = MaterialTheme.typography.bodySmall)
                        }
                        document.documentDate?.let { date ->
                            Text("Date: $date", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            text = "Pages: ${document.pageCount} • Size: ${Formatter.formatShortFileSize(context, document.fileSizeBytes)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Status: ${document.processingStatus.name}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        document.errorMessage?.let { err ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            if (uiState.entities.isNotEmpty() || uiState.tags.isNotEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (uiState.entities.isNotEmpty()) {
                                Text("Extracted Intelligence", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(6.dp))
                                uiState.entities.forEach { entity ->
                                    Text(
                                        text = "${entity.type.name}: ${entity.value}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            if (uiState.tags.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Tags", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(4.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    uiState.tags.forEach { tag ->
                                        AssistChip(onClick = {}, label = { Text("#$tag") })
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.previewBitmap != null) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            bitmap = uiState.previewBitmap.asImageBitmap(),
                            contentDescription = "First page preview",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                        )
                    }
                }
            } else if (uiState.isLoadingPreview) {
                item {
                    CircularProgressIndicator(modifier = Modifier.padding(8.dp))
                }
            }

            item {
                Text("Extracted Text", style = MaterialTheme.typography.titleMedium)
            }

            if (uiState.pages.isEmpty()) {
                item {
                    Text(
                        text = if (document.isScanned) {
                            "No embedded text found (scanned PDF). OCR support will be added in Milestone 4."
                        } else {
                            "No extractable text found in this document."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(uiState.pages, key = { it.pageNumber }) { page ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Page ${page.pageNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = page.text.ifBlank { "(Empty page)" },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
