package com.docmind.app

import android.app.Application
import com.docmind.core.background.BackgroundDependenciesProvider
import com.docmind.core.background.BackgroundWorkScheduler
import com.docmind.core.background.DocMindPreferences
import com.docmind.core.database.DocMindDatabase
import com.docmind.core.database.dao.DocumentDao
import com.docmind.core.database.dao.FtsSearchHelper
import com.docmind.core.embeddings.OnnxEmbeddingEngine
import com.docmind.core.llm.GgufModelManager
import com.docmind.core.llm.LocalLlmEngine
import com.docmind.core.ocr.MlKitOcrProcessor
import com.docmind.core.pdf.PdfBoxTextExtractor
import com.docmind.core.pdf.PdfPageRenderer
import com.docmind.data.repository.DocumentRepositoryImpl
import com.docmind.data.repository.SearchRepositoryImpl
import com.docmind.domain.repository.DocumentRepository
import com.docmind.domain.repository.SearchRepository
import com.docmind.ml.DocumentIntelligenceEngine

class AppContainer(application: Application) {
    val preferences: DocMindPreferences by lazy {
        DocMindPreferences(application)
    }

    val backgroundWorkScheduler: BackgroundWorkScheduler by lazy {
        BackgroundWorkScheduler(application)
    }

    val database: DocMindDatabase by lazy {
        DocMindDatabase.getInstance(application)
    }

    val pdfTextExtractor: PdfBoxTextExtractor by lazy {
        PdfBoxTextExtractor(application)
    }

    val pdfPageRenderer: PdfPageRenderer by lazy {
        PdfPageRenderer(application)
    }

    val ocrProcessor: MlKitOcrProcessor by lazy {
        MlKitOcrProcessor(pdfPageRenderer)
    }

    val ftsSearchHelper: FtsSearchHelper by lazy {
        FtsSearchHelper(database)
    }

    val embeddingEngine: OnnxEmbeddingEngine by lazy {
        OnnxEmbeddingEngine(application)
    }

    val ggufModelManager: GgufModelManager by lazy {
        GgufModelManager(application)
    }

    val localLlmEngine: LocalLlmEngine by lazy {
        LocalLlmEngine(ggufModelManager)
    }

    val intelligenceEngine: DocumentIntelligenceEngine by lazy {
        DocumentIntelligenceEngine()
    }

    val documentRepository: DocumentRepository by lazy {
        DocumentRepositoryImpl(
            context = application,
            documentDao = database.documentDao(),
            processingJobDao = database.processingJobDao(),
            pdfTextExtractor = pdfTextExtractor,
            intelligenceEngine = intelligenceEngine,
            ftsSearchHelper = ftsSearchHelper,
            embeddingDao = database.embeddingDao(),
            embeddingEngine = embeddingEngine,
            ocrProcessor = ocrProcessor,
            isOcrEnabled = { preferences.ocrEnabled },
            isSemanticEnabled = { preferences.semanticSearchEnabled }
        )
    }

    val searchRepository: SearchRepository by lazy {
        SearchRepositoryImpl(
            documentDao = database.documentDao(),
            embeddingDao = database.embeddingDao(),
            ftsSearchHelper = ftsSearchHelper,
            embeddingEngine = embeddingEngine,
            localLlmEngine = localLlmEngine
        )
    }
}

class DocMindApplication : Application(), BackgroundDependenciesProvider {
    lateinit var container: AppContainer
        private set

    override val documentDao: DocumentDao
        get() = container.database.documentDao()

    override val documentRepository: DocumentRepository
        get() = container.documentRepository

    override val docMindPreferences: DocMindPreferences
        get() = container.preferences

    override val backgroundWorkScheduler: BackgroundWorkScheduler
        get() = container.backgroundWorkScheduler

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Resume any pending or interrupted jobs cleanly in background.
        container.backgroundWorkScheduler.enqueueIndexing(
            requiresBatteryNotLow = container.preferences.batteryAwareProcessing
        )
        if (container.preferences.watchedFolderUri != null) {
            container.backgroundWorkScheduler.schedulePeriodicFolderScan(
                requiresBatteryNotLow = container.preferences.batteryAwareProcessing
            )
        }
    }
}
