package com.docmind.ml.classification

import com.docmind.domain.model.DocumentType

class DocumentClassifier {

    /**
     * Multi-label deterministic classification combining content, metadata, and filename.
     * Content signals carry higher weight than filename signals so misleading filenames
     * (e.g. download_12345.pdf) do not misclassify the document.
     */
    fun classify(
        filename: String,
        metadataTitle: String?,
        extractedText: String
    ): List<DocumentType> {
        val textLower = extractedText.lowercase()
        val metaLower = (metadataTitle ?: "").lowercase()
        val fileLower = filename.lowercase()

        val scores = mutableMapOf<DocumentType, Int>()

        for ((type, rules) in CATEGORY_RULES) {
            var score = 0
            for ((keyword, weight) in rules) {
                if (textLower.contains(keyword)) score += weight * 3
                if (metaLower.contains(keyword)) score += weight * 2
                if (fileLower.contains(keyword)) score += weight
            }
            if (score >= MIN_CATEGORY_SCORE) {
                scores[type] = score
            }
        }

        if (scores.isEmpty()) {
            return listOf(DocumentType.OTHER)
        }

        return scores.entries
            .sortedByDescending { it.value }
            .map { it.key }
    }

    companion object {
        private const val MIN_CATEGORY_SCORE = 6

        private val CATEGORY_RULES: Map<DocumentType, List<Pair<String, Int>>> = mapOf(
            DocumentType.CERTIFICATE to listOf(
                "certificate" to 4,
                "certify that" to 4,
                "awarded to" to 3,
                "presented to" to 3,
                "completion" to 2,
                "credential id" to 4,
                "hackathon" to 3,
                "springboard" to 2,
                "badge" to 2
            ),
            DocumentType.INTERNSHIP to listOf(
                "internship" to 5,
                "intern" to 3,
                "stipend" to 4,
                "summer intern" to 4,
                "winter intern" to 4,
                "offer of internship" to 5
            ),
            DocumentType.EDUCATION to listOf(
                "university" to 3,
                "college" to 3,
                "semester" to 4,
                "transcript" to 4,
                "marksheet" to 5,
                "grade" to 2,
                "cgpa" to 5,
                "sgpa" to 5,
                "syllabus" to 4,
                "bachelor" to 3,
                "degree" to 2,
                "roll no" to 3,
                "registration no" to 2
            ),
            DocumentType.EMPLOYMENT to listOf(
                "offer letter" to 4,
                "employment" to 4,
                "appointment letter" to 5,
                "salary" to 3,
                "payslip" to 5,
                "compensation" to 3,
                "ctc" to 4,
                "joining date" to 4,
                "experience letter" to 5,
                "relieving letter" to 5
            ),
            DocumentType.FINANCE to listOf(
                "bank statement" to 5,
                "account statement" to 5,
                "balance" to 2,
                "ifsc" to 4,
                "tax" to 3,
                "income tax" to 5,
                "itr" to 4,
                "gst" to 3,
                "loan" to 3,
                "mutual fund" to 4
            ),
            DocumentType.RECEIPT to listOf(
                "receipt" to 4,
                "invoice" to 4,
                "total amount" to 3,
                "subtotal" to 3,
                "paid" to 2,
                "payment confirmation" to 4,
                "order id" to 3,
                "billing" to 2
            ),
            DocumentType.IDENTITY to listOf(
                "passport" to 5,
                "aadhaar" to 5,
                "pan card" to 5,
                "permanent account number" to 5,
                "driving licence" to 5,
                "driver license" to 5,
                "voter id" to 5,
                "date of birth" to 2,
                "identity card" to 5
            ),
            DocumentType.LEGAL to listOf(
                "agreement" to 3,
                "contract" to 4,
                "terms and conditions" to 4,
                "non-disclosure" to 5,
                "nda" to 4,
                "affidavit" to 5,
                "hereby" to 2,
                "jurisdiction" to 3
            ),
            DocumentType.MEDICAL to listOf(
                "prescription" to 5,
                "diagnosis" to 5,
                "patient" to 3,
                "hospital" to 3,
                "laboratory" to 3,
                "blood test" to 5,
                "radiology" to 5,
                "doctor" to 2
            ),
            DocumentType.PERSONAL to listOf(
                "resume" to 4,
                "curriculum vitae" to 5,
                "biodata" to 5,
                "cover letter" to 4,
                "itinerary" to 4,
                "boarding pass" to 5,
                "ticket" to 3
            )
        )
    }
}
