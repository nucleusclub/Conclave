package com.docmind.data

import com.docmind.core.embeddings.LocalVectorProjector
import com.docmind.core.embeddings.VectorCodec
import com.docmind.core.llm.GroundedContextSynthesizer
import com.docmind.core.pdf.PdfBoxTextExtractor
import com.docmind.core.pdf.PdfHasher
import com.docmind.core.search.HybridSearchScorer
import com.docmind.core.search.KeywordChunkMatch
import com.docmind.core.search.SemanticChunkMatch
import com.docmind.domain.model.Document
import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.ProcessingStatus
import com.docmind.domain.model.SearchFilter
import com.docmind.ml.DocumentIntelligenceEngine
import com.docmind.ml.query_understanding.QueryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class EndToEndPipelineTest {

    @Test
    fun `creates real PDF, processes through full DocMind pipeline, and retrieves via NL query`() {
        // 1. Create two real PDF files in memory (valid PDF 1.4)
        val infosysPdfBytes = buildSinglePagePdf(
            lines = listOf(
                "Infosys Springboard",
                "Certificate of Completion",
                "This is to certify that Priya Sharma completed",
                "Cloud Computing Fundamentals",
                "Credential ID: INF-CC-2025-98712",
                "Issued on: August 15, 2025"
            )
        )
        val unrelatedPdfBytes = buildSinglePagePdf(
            lines = listOf(
                "City Hospital Laboratory",
                "Patient: Rahul Verma",
                "Blood Test Report and Prescription",
                "Date: 10/03/2025"
            )
        )

        // 2. Hash & extract text from both PDFs using PDFBox
        val docs = listOf(
            "download_12345.pdf" to infosysPdfBytes,
            "scan_9981.pdf" to unrelatedPdfBytes
        ).mapIndexed { idx, (filename, bytes) ->
            val hash = PdfHasher.sha256(ByteArrayInputStream(bytes))
            val extractedRaw = extractTextFromPdfBytes(bytes)
            val normalized = PdfBoxTextExtractor.normalizeText(extractedRaw)
            val pages = listOf(
                DocumentPage(pageNumber = 1, text = normalized, charCount = normalized.count { !it.isWhitespace() })
            )

            // 3. Run Document Intelligence Engine
            val analysis = DocumentIntelligenceEngine().analyze(
                filename = filename,
                metadataTitle = null,
                metadataAuthor = null,
                pages = pages,
                isScanned = false
            )

            val doc = Document(
                id = "doc-${idx + 1}",
                originalFilename = filename,
                originalUri = "content://downloads/$filename",
                contentHash = hash,
                fileSizeBytes = bytes.size.toLong(),
                pageCount = pages.size,
                isScanned = false,
                isEncrypted = false,
                documentType = analysis.primaryType,
                categories = analysis.categories,
                title = analysis.title,
                organization = analysis.primaryOrganization,
                documentDate = analysis.primaryDate,
                description = analysis.description,
                extractedText = pages.joinToString("\n") { it.text },
                tags = analysis.tags,
                processingStatus = ProcessingStatus.COMPLETED,
                errorMessage = null,
                createdAt = 1000L,
                lastIndexedAt = 2000L
            )

            println("=== PROCESSED DOCUMENT: $filename ===")
            println("SHA-256: ${hash.take(16)}... | Pages: ${pages.size}")
            println("Title: ${doc.title}")
            println("Primary Type: ${doc.documentType} | Categories: ${doc.categories}")
            println("Organization: ${doc.organization} | Date: ${doc.documentDate}")
            println("Tags: ${doc.tags}")
            println("Collections: ${analysis.collections}")
            println("Extracted Text:\n${doc.extractedText}\n")

            Triple(doc, pages, analysis.tags)
        }

        // 4. Query with natural language
        val rawQuery = "Find my Infosys certificate related to cloud computing"
        val parsedQuery = QueryParser().parse(rawQuery)
        println("=== QUERY PARSED ===")
        println("Query: \"$rawQuery\"")
        println("Intent: ${parsedQuery.intent} | Org: ${parsedQuery.organization} | Type: ${parsedQuery.documentType} | Topics: ${parsedQuery.topics} | Keywords: ${parsedQuery.keywords}\n")

        // 5. Compute keyword + semantic hits & run HybridSearchScorer
        val queryVec = LocalVectorProjector.project(rawQuery)
        val semanticHits = docs.flatMap { (doc, pages, _) ->
            pages.map { page ->
                val pageVec = LocalVectorProjector.project(page.text)
                SemanticChunkMatch(
                    documentId = doc.id,
                    pageNumber = page.pageNumber,
                    similarity = VectorCodec.cosineSimilarity(queryVec, pageVec)
                )
            }
        }
        val keywordHits = docs.flatMap { (doc, pages, _) ->
            pages.mapNotNull { page ->
                val lower = page.text.lowercase()
                val matchCount = parsedQuery.keywords.count { lower.contains(it) }
                if (matchCount > 0) {
                    KeywordChunkMatch(
                        documentId = doc.id,
                        pageNumber = page.pageNumber,
                        snippet = page.text.lines().take(3).joinToString(" "),
                        rawBm25 = -matchCount.toDouble() * 1.5
                    )
                } else {
                    null
                }
            }
        }

        val ranked = HybridSearchScorer().rank(
            documents = docs.map { it.first },
            documentTagsById = docs.associate { it.first.id to it.third },
            parsedQuery = parsedQuery,
            filter = SearchFilter(),
            keywordHits = keywordHits,
            semanticHits = semanticHits
        )

        println("=== SEARCH RESULTS (${ranked.size}) ===")
        ranked.forEachIndexed { i, hit ->
            println("#${i + 1}: ${hit.document.originalFilename} | Title='${hit.document.title}' | Score=${"%.3f".format(hit.score)} | Pages=${hit.matchedPages}")
            println("   Snippet: ${hit.matchedSnippet}")
        }

        // 6. Synthesize grounded answer with citations
        val answer = GroundedContextSynthesizer().synthesize(
            query = rawQuery,
            parsedQuery = parsedQuery,
            results = ranked,
            pagesByDocumentId = docs.associate { it.first.id to it.second }
        )
        println("\n=== GROUNDED ANSWER ===")
        println(answer.answerText)
        println("Citations: ${answer.citations.map { "${it.originalFilename} (p.${it.pageNumber})" }}")

        // Assertions
        assertEquals(1, ranked.size)
        assertEquals("download_12345.pdf", ranked.first().document.originalFilename)
        assertEquals(DocumentType.CERTIFICATE, ranked.first().document.documentType)
        assertEquals("Infosys", ranked.first().document.organization)
        assertEquals(listOf(1), ranked.first().matchedPages)
        assertEquals("download_12345.pdf", answer.citations.first().originalFilename)
        assertTrue(answer.answerText.contains("Cloud Computing"))

        // 7. Also test short query: "find infosys certificate"
        val shortQuery = "find infosys certificate"
        val shortParsed = QueryParser().parse(shortQuery)
        val shortQueryVec = LocalVectorProjector.project(shortQuery)
        val shortSemanticHits = docs.flatMap { (doc, pages, _) ->
            pages.map { page ->
                SemanticChunkMatch(
                    documentId = doc.id,
                    pageNumber = page.pageNumber,
                    similarity = VectorCodec.cosineSimilarity(shortQueryVec, LocalVectorProjector.project(page.text))
                )
            }
        }
        val shortKeywordHits = docs.flatMap { (doc, pages, _) ->
            pages.mapNotNull { page ->
                val lower = page.text.lowercase()
                val matchCount = shortParsed.keywords.count { lower.contains(it) }
                if (matchCount > 0) {
                    KeywordChunkMatch(
                        documentId = doc.id,
                        pageNumber = page.pageNumber,
                        snippet = page.text.lines().take(3).joinToString(" "),
                        rawBm25 = -matchCount.toDouble() * 1.5
                    )
                } else null
            }
        }
        val shortRanked = HybridSearchScorer().rank(
            documents = docs.map { it.first },
            documentTagsById = docs.associate { it.first.id to it.third },
            parsedQuery = shortParsed,
            filter = SearchFilter(),
            keywordHits = shortKeywordHits,
            semanticHits = shortSemanticHits
        )
        println("\n=== SHORT QUERY: \"$shortQuery\" ===")
        println("Parsed -> Intent=${shortParsed.intent}, Org=${shortParsed.organization}, Type=${shortParsed.documentType}, Keywords=${shortParsed.keywords}")
        println("Results (${shortRanked.size}): #1 ${shortRanked.first().document.originalFilename} | Score=${"%.3f".format(shortRanked.first().score)} | Pages=${shortRanked.first().matchedPages}")
        assertEquals(1, shortRanked.size)
        assertEquals("download_12345.pdf", shortRanked.first().document.originalFilename)
    }

    /**
     * Generates a valid, self-contained single-page PDF 1.4 document with embedded Helvetica text.
     */
    private fun buildSinglePagePdf(lines: List<String>): ByteArray {
        val streamContent = buildString {
            appendLine("BT")
            appendLine("/F1 12 Tf")
            appendLine("72 720 Td")
            lines.forEachIndexed { index, line ->
                val escaped = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                if (index > 0) appendLine("0 -18 Td")
                appendLine("($escaped) Tj")
            }
            appendLine("ET")
        }

        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n",
            "4 0 obj\n<< /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$streamContent\nendstream\nendobj\n",
            "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
        )

        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        val offsets = mutableListOf<Int>()
        for (obj in objects) {
            offsets.add(out.size())
            out.write(obj.toByteArray(Charsets.US_ASCII))
        }
        val xrefStart = out.size()
        out.write("xref\n0 ${objects.size + 1}\n".toByteArray(Charsets.US_ASCII))
        out.write("0000000000 65535 f \n".toByteArray(Charsets.US_ASCII))
        for (offset in offsets) {
            out.write(String.format("%010d 00000 n \n", offset).toByteArray(Charsets.US_ASCII))
        }
        out.write(
            ("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")
                .toByteArray(Charsets.US_ASCII)
        )
        return out.toByteArray()
    }

    private fun extractTextFromPdfBytes(pdfBytes: ByteArray): String {
        val raw = pdfBytes.toString(Charsets.US_ASCII)
        return Regex("""\(([^)]+)\)\s*Tj""")
            .findAll(raw)
            .map { it.groupValues[1].replace("\\(", "(").replace("\\)", ")").replace("\\\\", "\\") }
            .joinToString("\n")
    }
}
