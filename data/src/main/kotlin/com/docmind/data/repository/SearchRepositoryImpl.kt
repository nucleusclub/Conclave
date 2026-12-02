package com.docmind.data.repository

import com.docmind.core.database.dao.DocumentDao
import com.docmind.core.database.dao.EmbeddingDao
import com.docmind.core.database.dao.FtsSearchHelper
import com.docmind.core.embeddings.EmbeddingEngine
import com.docmind.core.embeddings.VectorCodec
import com.docmind.core.llm.LocalLlmEngine
import com.docmind.core.search.HybridSearchScorer
import com.docmind.core.search.KeywordChunkMatch
import com.docmind.core.search.SemanticChunkMatch
import com.docmind.data.mapper.toDomain
import com.docmind.data.mapper.toDomainPage
import com.docmind.domain.model.DocumentAnswer
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.SearchFilter
import com.docmind.domain.model.SearchResult
import com.docmind.domain.repository.SearchFilterSuggestions
import com.docmind.domain.repository.SearchRepository
import com.docmind.ml.query_understanding.QueryParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SearchRepositoryImpl(
    private val documentDao: DocumentDao,
    private val embeddingDao: EmbeddingDao,
    private val ftsSearchHelper: FtsSearchHelper,
    private val embeddingEngine: EmbeddingEngine,
    private val localLlmEngine: LocalLlmEngine? = null,
    private val queryParser: QueryParser = QueryParser(),
    private val scorer: HybridSearchScorer = HybridSearchScorer()
) : SearchRepository {

    override suspend fun search(
        query: String,
        filter: SearchFilter,
        limit: Int
    ): Pair<ParsedQuery, List<SearchResult>> = withContext(Dispatchers.IO) {
        val parsed = queryParser.parse(query)
        val docs = documentDao.getAllDocuments().map { it.toDomain() }
        if (docs.isEmpty()) {
            return@withContext parsed to emptyList()
        }

        val tagsByDoc = docs.associate { doc ->
            doc.id to documentDao.getTagNamesForDocument(doc.id)
        }

        val ftsQuery = scorer.buildFtsQuery(parsed.keywords)
        val keywordHits = if (ftsQuery.isNotBlank()) {
            ftsSearchHelper.searchChunks(ftsQuery, limit = 80).map { hit ->
                KeywordChunkMatch(
                    documentId = hit.documentId,
                    pageNumber = hit.pageNumber,
                    snippet = hit.snippet,
                    rawBm25 = hit.bm25Rank
                )
            }
        } else {
            emptyList()
        }

        val semanticHits = if (query.isNotBlank()) {
            val allEmbeddings = embeddingDao.getAllEmbeddings()
            if (allEmbeddings.isNotEmpty()) {
                val queryVec = embeddingEngine.embed(query)
                val chunkMap = documentDao.getAllChunks().associateBy { it.id }
                allEmbeddings.mapNotNull { emb ->
                    if (emb.dimensions != queryVec.size) return@mapNotNull null
                    val vec = VectorCodec.fromByteArray(emb.vector)
                    val sim = VectorCodec.cosineSimilarity(queryVec, vec)
                    val page = chunkMap[emb.chunkId]?.pageNumber ?: 1
                    SemanticChunkMatch(
                        documentId = emb.documentId,
                        pageNumber = page,
                        similarity = sim
                    )
                }
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        val ranked = scorer.rank(
            documents = docs,
            documentTagsById = tagsByDoc,
            parsedQuery = parsed,
            filter = filter,
            keywordHits = keywordHits,
            semanticHits = semanticHits,
            limit = limit
        )
        parsed to ranked
    }

    override suspend fun answerFromResults(
        query: String,
        parsedQuery: ParsedQuery,
        results: List<SearchResult>
    ): DocumentAnswer = withContext(Dispatchers.IO) {
        val pagesByDoc = results.take(5).associate { hit ->
            hit.document.id to documentDao.getChunksForDocument(hit.document.id).map { it.toDomainPage() }
        }
        val engine = localLlmEngine
            ?: return@withContext com.docmind.core.llm.GroundedContextSynthesizer()
                .synthesize(query, parsedQuery, results, pagesByDoc, usedLocalLlm = false)
        engine.answerFromContext(
            query = query,
            parsedQuery = parsedQuery,
            results = results,
            pagesByDocumentId = pagesByDoc
        )
    }

    override suspend fun getFilterSuggestions(): SearchFilterSuggestions = withContext(Dispatchers.IO) {
        val orgs = documentDao.getDistinctOrganizations()
        val tags = documentDao.getAllTagNames()
        val years = documentDao.getAllDocuments()
            .mapNotNull { it.documentDate?.take(4)?.takeIf { y -> y.length == 4 && y.all(Char::isDigit) } }
            .distinct()
            .sortedDescending()
        SearchFilterSuggestions(
            organizations = orgs,
            years = years,
            tags = tags
        )
    }
}
