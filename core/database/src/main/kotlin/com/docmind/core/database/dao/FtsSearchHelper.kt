package com.docmind.core.database.dao

import androidx.sqlite.db.SupportSQLiteDatabase
import com.docmind.core.database.DocMindDatabase

data class FtsChunkHit(
    val chunkId: String,
    val documentId: String,
    val pageNumber: Int,
    val snippet: String,
    val bm25Rank: Double
)

class FtsSearchHelper(private val database: DocMindDatabase) {

    fun indexDocumentChunks(
        documentId: String,
        title: String,
        originalFilename: String,
        organization: String,
        tagsText: String,
        entitiesText: String,
        chunks: List<Triple<String, Int, String>>
    ) {
        val db = database.openHelper.writableDatabase
        db.beginTransaction()
        try {
            if (isFts5TablePresent(db)) {
                db.execSQL("DELETE FROM document_search_fts WHERE document_id = ?", arrayOf(documentId))
                for ((chunkId, pageNumber, content) in chunks) {
                    db.execSQL(
                        """
                        INSERT INTO document_search_fts(
                            chunk_id, document_id, page_number, title, original_filename,
                            organization, tags_text, entities_text, content
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                        arrayOf(
                            chunkId,
                            documentId,
                            pageNumber.toString(),
                            title,
                            originalFilename,
                            organization,
                            tagsText,
                            entitiesText,
                            content
                        )
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteDocumentFromFts(documentId: String) {
        val db = database.openHelper.writableDatabase
        if (isFts5TablePresent(db)) {
            db.execSQL("DELETE FROM document_search_fts WHERE document_id = ?", arrayOf(documentId))
        }
    }

    fun clearFtsIndex() {
        val db = database.openHelper.writableDatabase
        if (isFts5TablePresent(db)) {
            db.execSQL("DELETE FROM document_search_fts")
        }
    }

    fun searchChunks(ftsQuery: String, limit: Int = 60): List<FtsChunkHit> {
        if (ftsQuery.isBlank()) return emptyList()
        val db = database.openHelper.readableDatabase
        if (!isFts5TablePresent(db)) {
            return fallbackLikeSearch(db, ftsQuery, limit)
        }

        val hits = mutableListOf<FtsChunkHit>()
        val sql = """
            SELECT
                chunk_id,
                document_id,
                CAST(page_number AS INTEGER) AS page_num,
                snippet(document_search_fts, 8, '', '', '...', 18) AS matched_snippet,
                bm25(document_search_fts, 0.0, 0.0, 0.0, 3.0, 1.5, 2.5, 2.0, 2.0, 1.0) AS rank_score
            FROM document_search_fts
            WHERE document_search_fts MATCH ?
            ORDER BY rank_score ASC
            LIMIT ?
        """.trimIndent()

        runCatching {
            db.query(sql, arrayOf(ftsQuery, limit.toString())).use { cursor ->
                while (cursor.moveToNext()) {
                    hits.add(
                        FtsChunkHit(
                            chunkId = cursor.getString(0),
                            documentId = cursor.getString(1),
                            pageNumber = cursor.getInt(2),
                            snippet = cursor.getString(3) ?: "",
                            bm25Rank = cursor.getDouble(4)
                        )
                    )
                }
            }
        }
        return hits
    }

    private fun fallbackLikeSearch(db: SupportSQLiteDatabase, rawQuery: String, limit: Int): List<FtsChunkHit> {
        val terms = rawQuery.split(Regex("\\s+")).filter { it.isNotBlank() }.take(4)
        if (terms.isEmpty()) return emptyList()
        val likeArg = "%${terms.first()}%"
        val hits = mutableListOf<FtsChunkHit>()
        db.query(
            """
            SELECT c.id, c.document_id, c.page_number, substr(c.content, 1, 140)
            FROM document_chunks c
            INNER JOIN documents d ON d.id = c.document_id
            WHERE c.content LIKE ? OR d.title LIKE ? OR d.organization LIKE ? OR d.original_filename LIKE ?
            LIMIT ?
            """.trimIndent(),
            arrayOf(likeArg, likeArg, likeArg, likeArg, limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                hits.add(
                    FtsChunkHit(
                        chunkId = cursor.getString(0),
                        documentId = cursor.getString(1),
                        pageNumber = cursor.getInt(2),
                        snippet = cursor.getString(3) ?: "",
                        bm25Rank = -1.0
                    )
                )
            }
        }
        return hits
    }

    private fun isFts5TablePresent(db: SupportSQLiteDatabase): Boolean {
        return runCatching {
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='document_search_fts'").use { c ->
                c.moveToFirst()
            }
        }.getOrDefault(false)
    }

    companion object {
        const val CREATE_FTS5_SQL = """
            CREATE VIRTUAL TABLE IF NOT EXISTS document_search_fts USING fts5(
                chunk_id UNINDEXED,
                document_id UNINDEXED,
                page_number UNINDEXED,
                title,
                original_filename,
                organization,
                tags_text,
                entities_text,
                content,
                tokenize='unicode61'
            )
        """
    }
}
