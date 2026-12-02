package com.docmind.ml

import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.EntityType
import com.docmind.domain.model.ExtractedEntity
import com.docmind.ml.classification.DocumentClassifier
import com.docmind.ml.entity_extraction.EntityExtractor

data class DocumentAnalysisResult(
    val title: String,
    val primaryType: DocumentType,
    val categories: List<DocumentType>,
    val primaryOrganization: String?,
    val primaryDate: String?,
    val entities: List<ExtractedEntity>,
    val tags: List<String>,
    val collections: List<String>,
    val description: String
)

class DocumentIntelligenceEngine(
    private val entityExtractor: EntityExtractor = EntityExtractor(),
    private val classifier: DocumentClassifier = DocumentClassifier()
) {

    fun analyze(
        filename: String,
        metadataTitle: String?,
        metadataAuthor: String?,
        pages: List<DocumentPage>,
        isScanned: Boolean
    ): DocumentAnalysisResult {
        val combinedText = pages.joinToString("\n\n") { it.text }.trim()
        val entities = entityExtractor.extract(
            filename = filename,
            metadataTitle = metadataTitle,
            metadataAuthor = metadataAuthor,
            pages = pages
        )
        val categories = classifier.classify(
            filename = filename,
            metadataTitle = metadataTitle,
            extractedText = combinedText
        )
        val primaryType = categories.firstOrNull() ?: DocumentType.OTHER

        val orgEntities = entities.filter { it.type == EntityType.ORGANIZATION }
        // Prefer specific sub-brand or first prominent org; keep Infosys as primary if Infosys Springboard is present?
        // Actually, if "Infosys Springboard" and "Infosys" are both extracted, "Infosys" is cleaner for grouping,
        // while both remain in entities and collections/tags!
        val primaryOrg = orgEntities
            .firstOrNull { !it.value.contains("Springboard", ignoreCase = true) }?.value
            ?: orgEntities.firstOrNull()?.value

        val primaryDate = entities.firstOrNull { it.type == EntityType.DATE }?.value

        val resolvedTitle = resolveTitle(
            filename = filename,
            metadataTitle = metadataTitle,
            pages = pages,
            primaryType = primaryType,
            primaryOrg = primaryOrg
        )

        val tags = buildTags(categories, entities)
        val collections = buildCollections(categories, entities)
        val description = buildDescription(
            pageCount = pages.size,
            isScanned = isScanned,
            primaryType = primaryType,
            primaryOrg = primaryOrg,
            text = combinedText
        )

        return DocumentAnalysisResult(
            title = resolvedTitle,
            primaryType = primaryType,
            categories = categories,
            primaryOrganization = primaryOrg,
            primaryDate = primaryDate,
            entities = entities,
            tags = tags,
            collections = collections,
            description = description
        )
    }

    private fun resolveTitle(
        filename: String,
        metadataTitle: String?,
        pages: List<DocumentPage>,
        primaryType: DocumentType,
        primaryOrg: String?
    ): String {
        if (!metadataTitle.isNullOrBlank() && !isGenericFilename(metadataTitle)) {
            return metadataTitle.trim()
        }

        val firstMeaningfulLine = pages.firstOrNull()?.text
            ?.lineSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.length in 6..90 && !it.all { ch -> ch.isDigit() || ch == '-' || ch == '/' } }

        if (!firstMeaningfulLine.isNullOrBlank()) {
            return firstMeaningfulLine
        }

        val cleanFilename = filename.removeSuffix(".pdf").removeSuffix(".PDF")
        if (!isGenericFilename(cleanFilename)) {
            return cleanFilename
        }

        return listOfNotNull(primaryOrg, primaryType.displayName.removeSuffix("s"))
            .joinToString(" ")
            .ifBlank { cleanFilename }
    }

    private fun isGenericFilename(name: String): Boolean {
        val lower = name.lowercase().removeSuffix(".pdf")
        return lower.startsWith("download_") ||
            lower.startsWith("img_") ||
            lower.startsWith("scan_") ||
            lower.startsWith("doc_") ||
            lower.matches(Regex("""^(document|file|untitled)[_\-\s]*\d*$"""))
    }

    private fun buildTags(
        categories: List<DocumentType>,
        entities: List<ExtractedEntity>
    ): List<String> {
        val tags = linkedSetOf<String>()
        categories.filter { it != DocumentType.OTHER }.forEach { tags.add(it.displayName.lowercase()) }
        entities.filter {
            it.type == EntityType.ORGANIZATION ||
                it.type == EntityType.TOPIC ||
                it.type == EntityType.SKILL
        }.forEach { tags.add(it.value.lowercase()) }
        entities.firstOrNull { it.type == EntityType.DATE }?.let { date ->
            val year = date.value.take(4)
            if (year.all { it.isDigit() }) tags.add(year)
        }
        return tags.toList()
    }

    private fun buildCollections(
        categories: List<DocumentType>,
        entities: List<ExtractedEntity>
    ): List<String> {
        val collections = linkedSetOf<String>()
        categories.forEach { collections.add(it.displayName) }
        entities.filter { it.type == EntityType.ORGANIZATION }
            .take(3)
            .forEach { collections.add(it.value) }
        if (entities.any { it.type == EntityType.SKILL || it.type == EntityType.TOPIC }) {
            collections.add("Technical Documents")
        }
        return collections.toList()
    }

    private fun buildDescription(
        pageCount: Int,
        isScanned: Boolean,
        primaryType: DocumentType,
        primaryOrg: String?,
        text: String
    ): String {
        if (isScanned && text.isBlank()) {
            return "Scanned PDF ($pageCount pages). OCR will extract text in background."
        }
        val snippet = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(3)
            .joinToString(" ")
            .take(180)
        if (snippet.isNotBlank()) return snippet
        return listOfNotNull(primaryOrg, primaryType.displayName)
            .joinToString(" • ")
            .ifBlank { "PDF document ($pageCount pages)" }
    }
}
