package com.docmind.ml.query_understanding

import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.QueryIntent

class QueryParser {

    fun parse(rawQuery: String): ParsedQuery {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return ParsedQuery(rawQuery = rawQuery, intent = QueryIntent.RETRIEVE)
        }

        val lower = trimmed.lowercase()
        val intent = when {
            lower.startsWith("summarize") || lower.contains("summary of") || lower.contains("summarize all") ->
                QueryIntent.SUMMARIZE
            lower.startsWith("what ") || lower.startsWith("who ") || lower.startsWith("when ") ||
                lower.startsWith("where ") || trimmed.endsWith("?") ->
                QueryIntent.QUESTION_ANSWERING
            else -> QueryIntent.RETRIEVE
        }

        val organization = KNOWN_ORGS.firstOrNull { (_, pattern) -> pattern.containsMatchIn(trimmed) }?.first
        val documentType = TYPE_PATTERNS.firstOrNull { (_, pattern) -> pattern.containsMatchIn(trimmed) }?.first
        val year = Regex("""\b(19\d{2}|20\d{2})\b""").find(trimmed)?.value

        val topics = TOPIC_PATTERNS.filter { (_, pattern) -> pattern.containsMatchIn(trimmed) }.map { it.first }

        val keywords = lower
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .distinct()

        return ParsedQuery(
            rawQuery = trimmed,
            intent = intent,
            organization = organization,
            documentType = documentType,
            year = year,
            topics = topics,
            keywords = keywords
        )
    }

    companion object {
        private val STOP_WORDS = setOf(
            "find", "show", "search", "for", "get", "all", "my", "the", "a", "an",
            "in", "on", "of", "to", "from", "with", "related", "containing",
            "where", "i", "me", "document", "documents", "doc", "docs", "file", "files",
            "pdf", "pdfs", "please", "that", "this", "is", "are", "was", "were",
            "received", "learned", "about", "summarize", "summary"
        )

        private val KNOWN_ORGS = listOf(
            "Infosys Springboard" to Regex("""\binfosys\s+springboard\b""", RegexOption.IGNORE_CASE),
            "Infosys" to Regex("""\binfosys\b""", RegexOption.IGNORE_CASE),
            "Amazon Web Services" to Regex("""\b(amazon\s+web\s+services|aws)\b""", RegexOption.IGNORE_CASE),
            "Google Cloud" to Regex("""\bgoogle\s+cloud\b""", RegexOption.IGNORE_CASE),
            "Google" to Regex("""\bgoogle\b""", RegexOption.IGNORE_CASE),
            "Microsoft" to Regex("""\bmicrosoft\b""", RegexOption.IGNORE_CASE),
            "Coursera" to Regex("""\bcoursera\b""", RegexOption.IGNORE_CASE),
            "Udemy" to Regex("""\budemy\b""", RegexOption.IGNORE_CASE),
            "NPTEL" to Regex("""\bnptel\b""", RegexOption.IGNORE_CASE),
            "IBM" to Regex("""\bibm\b""", RegexOption.IGNORE_CASE),
            "Oracle" to Regex("""\boracle\b""", RegexOption.IGNORE_CASE),
            "Cisco" to Regex("""\bcisco\b""", RegexOption.IGNORE_CASE),
            "TCS" to Regex("""\btcs\b""", RegexOption.IGNORE_CASE),
            "Wipro" to Regex("""\bwipro\b""", RegexOption.IGNORE_CASE),
            "Accenture" to Regex("""\baccenture\b""", RegexOption.IGNORE_CASE)
        )

        private val TYPE_PATTERNS = listOf(
            DocumentType.CERTIFICATE to Regex("""\bcertificates?\b""", RegexOption.IGNORE_CASE),
            DocumentType.INTERNSHIP to Regex("""\binternships?\b|\bintern\b""", RegexOption.IGNORE_CASE),
            DocumentType.EDUCATION to Regex("""\b(college|university|marksheets?|transcripts?|semester|degree|education)\b""", RegexOption.IGNORE_CASE),
            DocumentType.EMPLOYMENT to Regex("""\b(offer\s+letter|payslips?|salary|employment|experience\s+letter)\b""", RegexOption.IGNORE_CASE),
            DocumentType.FINANCE to Regex("""\b(bank|statement|tax|itr|finance|financial)\b""", RegexOption.IGNORE_CASE),
            DocumentType.RECEIPT to Regex("""\b(receipts?|invoices?)\b""", RegexOption.IGNORE_CASE),
            DocumentType.IDENTITY to Regex("""\b(passport|aadhaar|pan|license|identity)\b""", RegexOption.IGNORE_CASE),
            DocumentType.LEGAL to Regex("""\b(legal|contract|agreement|nda)\b""", RegexOption.IGNORE_CASE),
            DocumentType.MEDICAL to Regex("""\b(medical|prescription|hospital|lab\s+report)\b""", RegexOption.IGNORE_CASE),
            DocumentType.PERSONAL to Regex("""\b(resume|cv|ticket|boarding\s+pass)\b""", RegexOption.IGNORE_CASE)
        )

        private val TOPIC_PATTERNS = listOf(
            "Cloud Computing" to Regex("""\bcloud\s+computing\b""", RegexOption.IGNORE_CASE),
            "Kubernetes" to Regex("""\bkubernetes\b|\bk8s\b""", RegexOption.IGNORE_CASE),
            "Docker" to Regex("""\bdocker\b""", RegexOption.IGNORE_CASE),
            "Machine Learning" to Regex("""\bmachine\s+learning\b""", RegexOption.IGNORE_CASE),
            "Artificial Intelligence" to Regex("""\bartificial\s+intelligence\b|\bai\b""", RegexOption.IGNORE_CASE),
            "Cybersecurity" to Regex("""\bcyber\s*security\b""", RegexOption.IGNORE_CASE),
            "DevOps" to Regex("""\bdevops\b""", RegexOption.IGNORE_CASE),
            "Python" to Regex("""\bpython\b""", RegexOption.IGNORE_CASE),
            "Kotlin" to Regex("""\bkotlin\b""", RegexOption.IGNORE_CASE),
            "Android" to Regex("""\bandroid\b""", RegexOption.IGNORE_CASE)
        )
    }
}
