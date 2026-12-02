package com.docmind.ml.entity_extraction

import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.EntityType
import com.docmind.domain.model.ExtractedEntity

class EntityExtractor {

    fun extract(
        filename: String,
        metadataTitle: String?,
        metadataAuthor: String?,
        pages: List<DocumentPage>
    ): List<ExtractedEntity> {
        val entities = mutableListOf<ExtractedEntity>()
        val seen = mutableSetOf<Pair<EntityType, String>>()

        fun addUnique(type: EntityType, value: String, pageNumber: Int? = null, confidence: Float = 1.0f) {
            val cleaned = value.trim().replace(Regex("\\s+"), " ")
            if (cleaned.length < 2) return
            val key = type to cleaned.lowercase()
            if (seen.add(key)) {
                entities.add(
                    ExtractedEntity(
                        type = type,
                        value = cleaned,
                        normalizedValue = cleaned.lowercase(),
                        confidence = confidence,
                        pageNumber = pageNumber
                    )
                )
            }
        }

        val combinedText = buildString {
            metadataTitle?.let { appendLine(it) }
            metadataAuthor?.let { appendLine(it) }
            pages.forEach { appendLine(it.text) }
        }

        // 1. Known organizations & platforms
        for ((canonical, pattern) in KNOWN_ORGANIZATIONS) {
            val matchPage = pages.firstOrNull { pattern.containsMatchIn(it.text) }?.pageNumber
            if (matchPage != null || pattern.containsMatchIn(combinedText) || pattern.containsMatchIn(filename)) {
                addUnique(EntityType.ORGANIZATION, canonical, matchPage, confidence = 0.95f)
            }
        }

        // 2. Contextual organization suffixes & issuer phrases
        for (page in pages) {
            for (regex in ORG_PATTERNS) {
                regex.findAll(page.text).forEach { match ->
                    val candidate = match.groupValues.lastOrNull()?.trim() ?: return@forEach
                    if (candidate.length in 3..70 && !candidate.all { it.isDigit() }) {
                        addUnique(EntityType.ORGANIZATION, candidate, page.pageNumber, confidence = 0.8f)
                    }
                }
            }

            // 3. Person names from certificate / offer / academic phrasing
            for (regex in PERSON_PATTERNS) {
                regex.findAll(page.text).forEach { match ->
                    val name = match.groupValues.getOrNull(1)?.trim() ?: return@forEach
                    if (isPlausiblePersonName(name)) {
                        addUnique(EntityType.PERSON, name, page.pageNumber, confidence = 0.85f)
                    }
                }
            }

            // 4. Dates in multiple formats
            extractDates(page.text).forEach { normalizedDate ->
                addUnique(EntityType.DATE, normalizedDate, page.pageNumber, confidence = 0.9f)
            }

            // 5. Important identifiers (Reg No, Certificate ID, Roll No, Invoice #, etc.)
            for (regex in IDENTIFIER_PATTERNS) {
                regex.findAll(page.text).forEach { match ->
                    val idValue = match.groupValues.getOrNull(1)?.trim() ?: return@forEach
                    if (idValue.length in 4..40) {
                        addUnique(EntityType.IDENTIFIER, idValue, page.pageNumber, confidence = 0.9f)
                    }
                }
            }
        }

        // 6. Topics & Skills
        for ((canonical, pattern) in SKILL_TOPICS) {
            val matchPage = pages.firstOrNull { pattern.containsMatchIn(it.text) }?.pageNumber
            if (matchPage != null || pattern.containsMatchIn(combinedText) || pattern.containsMatchIn(filename)) {
                val type = if (canonical in PURE_TOPICS) EntityType.TOPIC else EntityType.SKILL
                addUnique(type, canonical, matchPage, confidence = 0.9f)
            }
        }

        return entities
    }

    private fun extractDates(text: String): List<String> {
        val results = mutableListOf<String>()

        // ISO: 2025-08-15
        Regex("""\b(19\d{2}|20\d{2})-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])\b""").findAll(text).forEach {
            results.add(it.value)
        }

        // DD/MM/YYYY or DD-MM-YYYY
        Regex("""\b(0?[1-9]|[12]\d|3[01])[/-](0?[1-9]|1[0-2])[/-](19\d{2}|20\d{2})\b""").findAll(text).forEach { m ->
            val d = m.groupValues[1].padStart(2, '0')
            val mo = m.groupValues[2].padStart(2, '0')
            val y = m.groupValues[3]
            results.add("$y-$mo-$d")
        }

        // Month DD, YYYY (e.g. August 15, 2025 or Aug 15, 2025)
        Regex("""\b(${MONTH_PATTERN})\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(19\d{2}|20\d{2})\b""", RegexOption.IGNORE_CASE)
            .findAll(text).forEach { m ->
                val monthNum = monthToNumber(m.groupValues[1])
                val d = m.groupValues[2].padStart(2, '0')
                val y = m.groupValues[3]
                if (monthNum != null) results.add("$y-$monthNum-$d")
            }

        // DD Month YYYY (e.g. 15th August 2025)
        Regex("""\b(\d{1,2})(?:st|nd|rd|th)?\s+(${MONTH_PATTERN}),?\s+(19\d{2}|20\d{2})\b""", RegexOption.IGNORE_CASE)
            .findAll(text).forEach { m ->
                val d = m.groupValues[1].padStart(2, '0')
                val monthNum = monthToNumber(m.groupValues[2])
                val y = m.groupValues[3]
                if (monthNum != null) results.add("$y-$monthNum-$d")
            }

        // Month YYYY (e.g. May 2025)
        Regex("""\b(${MONTH_PATTERN})\s+(19\d{2}|20\d{2})\b""", RegexOption.IGNORE_CASE)
            .findAll(text).forEach { m ->
                val monthNum = monthToNumber(m.groupValues[1])
                val y = m.groupValues[2]
                if (monthNum != null) results.add("$y-$monthNum")
            }

        return results.distinct()
    }

    private fun monthToNumber(raw: String): String? = when (raw.lowercase().take(3)) {
        "jan" -> "01"
        "feb" -> "02"
        "mar" -> "03"
        "apr" -> "04"
        "may" -> "05"
        "jun" -> "06"
        "jul" -> "07"
        "aug" -> "08"
        "sep" -> "09"
        "oct" -> "10"
        "nov" -> "11"
        "dec" -> "12"
        else -> null
    }

    private fun isPlausiblePersonName(name: String): Boolean {
        val words = name.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size !in 2..4) return false
        return words.all { it.first().isUpperCase() && it.length >= 2 }
    }

    companion object {
        private const val MONTH_PATTERN =
            "January|February|March|April|May|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec"

        private val KNOWN_ORGANIZATIONS = listOf(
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
            "TCS" to Regex("""\b(tcs|tata\s+consultancy\s+services)\b""", RegexOption.IGNORE_CASE),
            "Wipro" to Regex("""\bwipro\b""", RegexOption.IGNORE_CASE),
            "Accenture" to Regex("""\baccenture\b""", RegexOption.IGNORE_CASE),
            "CNCF" to Regex("""\b(cncf|cloud\s+native\s+computing\s+foundation)\b""", RegexOption.IGNORE_CASE),
            "Linux Foundation" to Regex("""\blinux\s+foundation\b""", RegexOption.IGNORE_CASE)
        )

        private val ORG_PATTERNS = listOf(
            Regex("""\b(?:issued\s+by|presented\s+by|offered\s+by|organization|company)\s*[:\-]\s*([A-Z][A-Za-z0-9&.,' ]{2,50})"""),
            Regex("""\b([A-Z][A-Za-z0-9&' ]{2,40}\s+(?:University|Institute of Technology|College|Academy|Technologies|Pvt\.?\s*Ltd\.?|Inc\.?|Corporation|Foundation))\b""")
        )

        private val PERSON_PATTERNS = listOf(
            Regex("""\b(?:awarded\s+to|presented\s+to|certify\s+that|conferred\s+upon)\s+([A-Z][a-z]+(?:\s+[A-Z][a-z]+){1,3})\b"""),
            Regex("""\b(?:Student\s+Name|Candidate\s+Name|Employee\s+Name|Name)\s*[:\-]\s*([A-Z][a-z]+(?:\s+[A-Z][a-z]+){1,3})\b""")
        )

        private val IDENTIFIER_PATTERNS = listOf(
            Regex("""\b(?:Registration\s*(?:No|Number|#)|Reg\.?\s*(?:No|Number|#))\s*[:\-]?\s*([A-Z0-9\-\/]{4,30})""", RegexOption.IGNORE_CASE),
            Regex("""\b(?:Certificate\s*(?:ID|No|Number|#)|Credential\s*ID)\s*[:\-]?\s*([A-Z0-9\-\/]{4,35})""", RegexOption.IGNORE_CASE),
            Regex("""\b(?:Roll\s*(?:No|Number|#)|USN|Student\s*ID|Employee\s*ID)\s*[:\-]?\s*([A-Z0-9\-\/]{4,30})""", RegexOption.IGNORE_CASE),
            Regex("""\b(?:Invoice\s*(?:No|Number|#)|Receipt\s*(?:No|Number|#)|Order\s*ID)\s*[:\-]?\s*([A-Z0-9\-\/]{4,30})""", RegexOption.IGNORE_CASE)
        )

        private val PURE_TOPICS = setOf(
            "Cloud Computing", "Machine Learning", "Artificial Intelligence",
            "Data Science", "Cybersecurity", "DevOps", "Web Development",
            "Database Management", "Networking", "Microservices"
        )

        private val SKILL_TOPICS = listOf(
            "Cloud Computing" to Regex("""\bcloud\s+computing\b""", RegexOption.IGNORE_CASE),
            "Kubernetes" to Regex("""\bkubernetes\b|\bk8s\b""", RegexOption.IGNORE_CASE),
            "Docker" to Regex("""\bdocker\b""", RegexOption.IGNORE_CASE),
            "AWS" to Regex("""\baws\b|\bamazon\s+web\s+services\b""", RegexOption.IGNORE_CASE),
            "Azure" to Regex("""\bazure\b""", RegexOption.IGNORE_CASE),
            "Google Cloud" to Regex("""\bgoogle\s+cloud\b|\bgcp\b""", RegexOption.IGNORE_CASE),
            "Machine Learning" to Regex("""\bmachine\s+learning\b""", RegexOption.IGNORE_CASE),
            "Artificial Intelligence" to Regex("""\bartificial\s+intelligence\b""", RegexOption.IGNORE_CASE),
            "Data Science" to Regex("""\bdata\s+science\b""", RegexOption.IGNORE_CASE),
            "Cybersecurity" to Regex("""\bcyber\s*security\b|\binformation\s+security\b""", RegexOption.IGNORE_CASE),
            "DevOps" to Regex("""\bdevops\b""", RegexOption.IGNORE_CASE),
            "Microservices" to Regex("""\bmicroservices\b""", RegexOption.IGNORE_CASE),
            "Web Development" to Regex("""\bweb\s+development\b""", RegexOption.IGNORE_CASE),
            "Database Management" to Regex("""\bdatabase\b|\bdbms\b""", RegexOption.IGNORE_CASE),
            "Networking" to Regex("""\bnetworking\b|\btcp/ip\b""", RegexOption.IGNORE_CASE),
            "Python" to Regex("""\bpython\b""", RegexOption.IGNORE_CASE),
            "Kotlin" to Regex("""\bkotlin\b""", RegexOption.IGNORE_CASE),
            "Java" to Regex("""\bjava\b""", RegexOption.IGNORE_CASE),
            "Android" to Regex("""\bandroid\b""", RegexOption.IGNORE_CASE),
            "Jetpack Compose" to Regex("""\bjetpack\s+compose\b""", RegexOption.IGNORE_CASE),
            "SQL" to Regex("""\bsql\b|\bpostgresql\b|\bmysql\b|\bsqlite\b""", RegexOption.IGNORE_CASE),
            "React" to Regex("""\breact\b""", RegexOption.IGNORE_CASE),
            "Terraform" to Regex("""\bterraform\b""", RegexOption.IGNORE_CASE),
            "Linux" to Regex("""\blinux\b""", RegexOption.IGNORE_CASE)
        )
    }
}
