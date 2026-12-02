package com.docmind.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.docmind.app.ui.collections.CollectionsScreen
import com.docmind.app.ui.collections.CollectionsViewModel
import com.docmind.app.ui.details.DocumentDetailsScreen
import com.docmind.app.ui.details.DocumentDetailsViewModel
import com.docmind.app.ui.home.HomeScreen
import com.docmind.app.ui.home.HomeViewModel
import com.docmind.app.ui.search.SearchScreen
import com.docmind.app.ui.search.SearchViewModel
import com.docmind.app.ui.settings.SettingsScreen
import com.docmind.app.ui.settings.SettingsViewModel
import com.docmind.app.ui.theme.DocMindTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as DocMindApplication).container
        val sharedUris = extractSharedPdfUris(intent)

        setContent {
            DocMindTheme {
                val navController = rememberNavController()
                val homeViewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(
                        repository = container.documentRepository,
                        workScheduler = container.backgroundWorkScheduler,
                        preferences = container.preferences
                    )
                )

                LaunchedEffect(sharedUris) {
                    if (sharedUris.isNotEmpty()) {
                        homeViewModel.importPdfs(sharedUris)
                    }
                }

                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()
                        HomeScreen(
                            uiState = uiState,
                            onImportPdfs = homeViewModel::importPdfs,
                            onDocumentClick = { docId -> navController.navigate("details/$docId") },
                            onSearchClick = { navController.navigate("search") },
                            onCollectionsClick = { navController.navigate("collections") },
                            onSettingsClick = { navController.navigate("settings") },
                            onDismissStatusMessage = homeViewModel::clearStatusMessage
                        )
                    }

                    composable("search") {
                        val searchViewModel: SearchViewModel = viewModel(
                            factory = SearchViewModel.factory(container.searchRepository)
                        )
                        val uiState by searchViewModel.uiState.collectAsStateWithLifecycle()
                        SearchScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onQueryChange = searchViewModel::onQueryChange,
                            onSearchSubmit = searchViewModel::executeSearch,
                            onQuickQuery = searchViewModel::applyQuickQuery,
                            onSummarizeResults = searchViewModel::summarizeCurrentResults,
                            onCategoryFilter = searchViewModel::setCategoryFilter,
                            onOrganizationFilter = searchViewModel::setOrganizationFilter,
                            onYearFilter = searchViewModel::setYearFilter,
                            onDocumentClick = { docId -> navController.navigate("details/$docId") }
                        )
                    }

                    composable("collections") {
                        val collectionsViewModel: CollectionsViewModel = viewModel(
                            factory = CollectionsViewModel.factory(container.documentRepository)
                        )
                        val uiState by collectionsViewModel.uiState.collectAsStateWithLifecycle()
                        CollectionsScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onSelectCollection = collectionsViewModel::selectCollection,
                            onDocumentClick = { docId -> navController.navigate("details/$docId") }
                        )
                    }

                    composable(
                        route = "details/{documentId}",
                        arguments = listOf(navArgument("documentId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val documentId = backStackEntry.arguments?.getString("documentId") ?: return@composable
                        val detailsViewModel: DocumentDetailsViewModel = viewModel(
                            factory = DocumentDetailsViewModel.factory(
                                documentId = documentId,
                                repository = container.documentRepository,
                                pageRenderer = container.pdfPageRenderer
                            )
                        )
                        val uiState by detailsViewModel.uiState.collectAsStateWithLifecycle()
                        DocumentDetailsScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onDeleteIndex = detailsViewModel::deleteDocumentIndex
                        )
                    }

                    composable("settings") {
                        val settingsViewModel: SettingsViewModel = viewModel(
                            factory = SettingsViewModel.factory(
                                context = applicationContext,
                                repository = container.documentRepository,
                                preferences = container.preferences,
                                workScheduler = container.backgroundWorkScheduler,
                                embeddingEngine = container.embeddingEngine,
                                ggufModelManager = container.ggufModelManager
                            )
                        )
                        val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                        SettingsScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onOcrToggle = settingsViewModel::setOcrEnabled,
                            onBatteryAwareToggle = settingsViewModel::setBatteryAwareProcessing,
                            onSemanticToggle = settingsViewModel::setSemanticSearchEnabled,
                            onSelectWatchedFolder = settingsViewModel::setWatchedFolder,
                            onScanNow = settingsViewModel::scanWatchedFolderNow,
                            onReindexAll = settingsViewModel::reindexAllDocuments,
                            onRetryFailed = settingsViewModel::retryFailedDocuments,
                            onImportGgufModel = settingsViewModel::importGgufModel,
                            onRemoveGgufModel = settingsViewModel::removeGgufModel,
                            onClearAllData = settingsViewModel::clearAllIndexedData
                        )
                    }
                }
            }
        }
    }

    private fun extractSharedPdfUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                uris?.toList().orEmpty()
            }
            else -> emptyList()
        }
    }
}
