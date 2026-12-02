package com.docmind.core.background

import com.docmind.core.database.dao.DocumentDao
import com.docmind.domain.repository.DocumentRepository

interface BackgroundDependenciesProvider {
    val documentDao: DocumentDao
    val documentRepository: DocumentRepository
    val docMindPreferences: DocMindPreferences
    val backgroundWorkScheduler: BackgroundWorkScheduler
}
