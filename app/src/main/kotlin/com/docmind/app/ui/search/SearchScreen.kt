package com.docmind.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.SearchResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onQuickQuery: (String) -> Unit,
    onSummarizeResults: () -> Unit,
    onCategoryFilter: (DocumentType?) -> Unit,
    onOrganizationFilter: (String?) -> Unit,
    onYearFilter: (String?) -> Unit,
    onDocumentClick: (String) -> Unit
) {
    val quickSuggestions = listOf(
        "Infosys cloud computing certificate",
        "Kubernetes",
        "Internship 2025",
        "Registration number"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search Documents") },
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
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Ask in natural language (e.g. my Infosys cloud certificate)") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = onSearchSubmit) {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (uiState.isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Filter chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    DocumentType.CERTIFICATE,
                    DocumentType.INTERNSHIP,
                    DocumentType.EDUCATION,
                    DocumentType.FINANCE
                ).forEach { type ->
                    FilterChip(
                        selected = uiState.filter.documentType == type,
                        onClick = { onCategoryFilter(type) },
                        label = { Text(type.displayName) }
                    )
                }
                uiState.suggestions.organizations.take(4).forEach { org ->
                    FilterChip(
                        selected = uiState.filter.organization == org,
                        onClick = { onOrganizationFilter(org) },
                        label = { Text(org) }
                    )
                }
                uiState.suggestions.years.take(3).forEach { yr ->
                    FilterChip(
                        selected = uiState.filter.year == yr,
                        onClick = { onYearFilter(yr) },
                        label = { Text(yr) }
                    )
                }
            }

            // Quick suggestions before first search
            if (!uiState.hasSearched) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Try asking:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickSuggestions.forEach { sample ->
                            AssistChip(
                                onClick = { onQuickQuery(sample) },
                                label = { Text(sample) }
                            )
                        }
                    }
                }
            } else {
                uiState.parsedQuery?.let { parsed ->
                    val constraints = buildList {
                        parsed.organization?.let { add("Org: $it") }
                        parsed.documentType?.let { add("Type: ${it.displayName}") }
                        parsed.year?.let { add("Year: $it") }
                        if (parsed.topics.isNotEmpty()) add("Topics: ${parsed.topics.joinToString()}")
                    }
                    if (constraints.isNotEmpty()) {
                        Text(
                            text = "Understood → ${constraints.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }

                if (uiState.results.isEmpty() && !uiState.isSearching) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        Text("No matching documents found", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Try fewer keywords or clear active filters.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val answer = uiState.answer
                        if (answer != null) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = if (answer.usedLocalLlm) "Grounded AI Answer (Local Model)" else "Grounded Summary & Citations",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = answer.answerText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        if (answer.citations.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                answer.citations.forEach { citation ->
                                                    AssistChip(
                                                        onClick = { onDocumentClick(citation.documentId) },
                                                        label = { Text("${citation.originalFilename} • p.${citation.pageNumber}") }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (uiState.results.isNotEmpty()) {
                            item {
                                OutlinedButton(
                                    onClick = onSummarizeResults,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Summarize Matching Documents")
                                }
                            }
                        }

                        items(uiState.results, key = { it.document.id }) { result ->
                            SearchResultCard(
                                result = result,
                                onClick = { onDocumentClick(result.document.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    result: SearchResult,
    onClick: () -> Unit
) {
    val doc = result.document
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = doc.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(
                    doc.originalFilename,
                    doc.organization,
                    doc.documentDate
                ).joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (result.matchedSnippet.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = result.matchedSnippet,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (result.matchedPages.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Matched page(s): ${result.matchedPages.joinToString(", ")}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
