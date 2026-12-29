package com.joaodegrandi.forgemasterassistente.ocr

import com.joaodegrandi.forgemasterassistente.model.PanelType
import com.joaodegrandi.forgemasterassistente.model.SourceId
import com.joaodegrandi.forgemasterassistente.parser.EquipmentSlotDetector
import com.joaodegrandi.forgemasterassistente.parser.StatParser
import java.util.Locale

data class FocusedNameCandidate(
    val raw: String,
    val confidence: Float,
)

data class FocusedNameSelection(
    val raw: String,
    val confidence: Float,
)

/** Pure consensus rules shared by the OCR pipeline and regression tests. */
object FocusedOcrConsensus {
    fun selectName(
        candidates: List<FocusedNameCandidate>,
        learnedEquipmentNames: Map<String, SourceId> = emptyMap(),
    ): FocusedNameSelection? {
        val validCandidates = candidates.filter { it.normalized().isNotBlank() }
        val agreeing = validCandidates.groupBy { it.normalized() }
            .values
            .bestAgreement()
            ?: validCandidates.groupBy { candidate ->
                EquipmentSlotDetector.detect(
                    parseSourceName(candidate.raw).second,
                    learnedEquipmentNames,
                )
            }
                .filterKeys { it != null }
                .values
                .bestAgreement()
            ?: return null
        val preferred = agreeing.maxWithOrNull(
            compareBy<FocusedNameCandidate>(
                { it.hasCompleteRarityBrackets() },
                { it.confidence },
            ),
        ) ?: return null
        return FocusedNameSelection(
            raw = preferred.raw,
            confidence = agreeing.map { it.confidence }
                .filter { it > 0f }
                .minOrNull()
                ?: 0f,
        )
    }

    fun selectLevel(rawVariants: List<String>): Int? {
        val candidates = rawVariants.mapNotNull(::parseFocusedLevel)
        val agreed = candidates.groupingBy { it }
            .eachCount()
            .filterValues { it >= 2 }
            .maxByOrNull { it.value }
            ?.key
        return agreed ?: candidates.distinct().singleOrNull()
    }

    fun contextualLevelOne(panelType: PanelType, rawLines: List<String>): Int? = 1.takeIf {
        panelType in setOf(PanelType.PET_DETAIL, PanelType.MOUNT_DETAIL) &&
            rawLines.any { line ->
                line.uppercase(Locale.ROOT)
                    .replace(Regex("[^A-Z0-9]+"), "")
                    .matches(Regex("L+V(?:1|T)"))
            }
    }

    fun parseSourceName(raw: String): Pair<String, String> {
        val cleaned = raw.trim().trimStart('(', '[', '{')
        val separatorIndex = cleaned.indexOfFirst { it == ']' || it == ')' || it == '}' }
        return if (separatorIndex in 1 until cleaned.lastIndex) {
            cleaned.substring(0, separatorIndex).trim() to
                cleaned.substring(separatorIndex + 1).trim()
        } else {
            "" to cleaned
        }
    }

    private fun parseFocusedLevel(raw: String): Int? {
        StatParser.parseLevel(raw)?.let { return it }
        val fixedFieldValue = Regex(
            pattern = """^\s*L(?:v|u)?[.,]?\s*([0-9]+)\s*$""",
            option = RegexOption.IGNORE_CASE,
        ).matchEntire(raw)?.groupValues?.get(1)?.toIntOrNull()
            ?: raw.trim().toIntOrNull()
        return fixedFieldValue?.takeIf { it in 1..999 }
    }

    private fun Collection<List<FocusedNameCandidate>>.bestAgreement(): List<FocusedNameCandidate>? =
        filter { it.size >= 2 }
            .maxWithOrNull(
                compareBy<List<FocusedNameCandidate>>(
                    { it.size },
                    { group -> group.maxOf(FocusedNameCandidate::confidence) },
                ),
            )

    private fun FocusedNameCandidate.normalized(): String = raw.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

    private fun FocusedNameCandidate.hasCompleteRarityBrackets(): Boolean =
        raw.indexOfFirst { it == '[' || it == '(' || it == '{' } >= 0 &&
            raw.indexOfFirst { it == ']' || it == ')' || it == '}' } > 0
}
