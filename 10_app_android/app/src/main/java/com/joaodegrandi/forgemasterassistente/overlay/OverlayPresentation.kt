package com.joaodegrandi.forgemasterassistente.overlay

import com.joaodegrandi.forgemasterassistente.model.ComparisonResult
import com.joaodegrandi.forgemasterassistente.model.PetComparison
import com.joaodegrandi.forgemasterassistente.model.Recommendation
import com.joaodegrandi.forgemasterassistente.model.SourceId
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

enum class ComparisonAction(val label: String) {
    DISCARD("Descartar leitura"),
    EQUIPPED("Equipei no jogo"),
    REREAD("Reler tela"),
}

enum class RecommendationTone { POSITIVE, NEGATIVE, NEUTRAL }

data class RecommendationHighlight(
    val range: IntRange,
    val tone: RecommendationTone,
)

object OverlayPresentation {
    const val POSITIVE_COLOR_ARGB: Int = -16743357 // #FF008443
    const val NEGATIVE_COLOR_ARGB: Int = -3790808 // #FFC62828

    val comparisonActions = listOf(
        ComparisonAction.DISCARD,
        ComparisonAction.EQUIPPED,
        ComparisonAction.REREAD,
    )

    fun formatComparison(result: ComparisonResult): String {
        val delta = result.delta?.multiply(BigDecimal("100"))
            ?.setScale(2, RoundingMode.HALF_UP)
            ?.toPlainString()
        val normalizedLevel = result.normalizedLevel
            ?.let { " · NORMALIZADO LV. $it" }
            .orEmpty()
        val header = when (result.recommendation) {
            Recommendation.EQUIPAR -> "MANTER  +${delta}%$normalizedLevel"
            Recommendation.VENDER -> "VENDER  ${delta}%$normalizedLevel"
            Recommendation.INCONCLUSIVO -> "INCONCLUSIVO$normalizedLevel"
        }
        val changes = result.changes.joinToString("\n") { change ->
            val ignored = if (change.affectsDecision) "" else " (ignorado na decisão)"
            "${change.label}: ${change.before.strip()} → ${change.after.strip()}$ignored"
        }
        return buildString {
            appendLine(header)
            appendLine(result.reason)
            appendLine("Dano: ${result.damageBefore.short()} → ${result.damageAfter.short()}")
            if (changes.isNotBlank()) append(changes)
        }.trim()
    }

    fun formatPetComparison(result: PetComparison): String = buildString {
        appendLine("Cenários do pet candidato")
        result.scenarios.forEach { scenario ->
            val recommendation = formatComparison(scenario).lineSequence().first()
            val explanation = scenario.reason.takeIf { scenario.delta == null }
                ?.let { " — $it" }
                .orEmpty()
            appendLine("${scenario.sourceId?.displayName()}: $recommendation$explanation")
        }
        append("Melhor substituição: ${result.best?.sourceId?.displayName() ?: "inconclusiva"}")
    }

    fun recommendationHighlights(message: String): List<RecommendationHighlight> =
        Regex("(?:MANTER|VENDER)[^\n]*").findAll(message).map { match ->
            RecommendationHighlight(
                range = match.range,
                tone = if (match.value.startsWith("MANTER")) {
                    RecommendationTone.POSITIVE
                } else {
                    RecommendationTone.NEGATIVE
                },
            )
        }.toList()

    fun initialPetSlot(result: PetComparison): SourceId =
        result.best?.sourceId?.takeIf { it in petIds } ?: SourceId.PET_1

    private fun BigDecimal.strip(): String = stripTrailingZeros().toPlainString()

    private fun BigDecimal.short(): String {
        val absolute = abs(toDouble())
        val (divisor, suffix) = when {
            absolute >= 1_000_000_000 -> BigDecimal("1000000000") to "b"
            absolute >= 1_000_000 -> BigDecimal("1000000") to "m"
            absolute >= 1_000 -> BigDecimal("1000") to "k"
            else -> BigDecimal.ONE to ""
        }
        return divide(divisor, 2, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString() + suffix
    }

    private fun SourceId.displayName(): String = when (this) {
        SourceId.HEAD -> "Cabeça"
        SourceId.TORSO -> "Torso"
        SourceId.GLOVE -> "Luva"
        SourceId.NECKLACE -> "Colar"
        SourceId.RING -> "Anel"
        SourceId.WEAPON -> "Arma"
        SourceId.BOOT -> "Bota"
        SourceId.BELT -> "Cinto"
        SourceId.MOUNT -> "Montaria"
        SourceId.PET_1 -> "Pet 1"
        SourceId.PET_2 -> "Pet 2"
        SourceId.PET_3 -> "Pet 3"
        SourceId.SKILLS -> "Skills"
    }

    private val petIds = setOf(SourceId.PET_1, SourceId.PET_2, SourceId.PET_3)
}
