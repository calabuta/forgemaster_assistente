package com.joaodegrandi.forgemasterassistente.overlay

import com.joaodegrandi.forgemasterassistente.model.ComparisonResult
import com.joaodegrandi.forgemasterassistente.model.PetComparison
import com.joaodegrandi.forgemasterassistente.model.Recommendation
import com.joaodegrandi.forgemasterassistente.model.SourceId
import com.joaodegrandi.forgemasterassistente.model.StatChange
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayPresentationTest {
    @Test
    fun primaryComparisonActionsStayInLowClickOrder() {
        assertEquals(
            listOf("Descartar leitura", "Equipei no jogo", "Reler tela"),
            OverlayPresentation.comparisonActions.map(ComparisonAction::label),
        )
        assertFalse(
            OverlayPresentation.comparisonActions.any {
                "confirmar valores" in it.label.lowercase()
            },
        )
    }

    @Test
    fun positiveAndNegativeRecommendationsIncludeDeltaAndCorrectTone() {
        val positive = OverlayPresentation.formatComparison(result("0.037", Recommendation.EQUIPAR))
        val negative = OverlayPresentation.formatComparison(result("-0.041", Recommendation.VENDER))

        assertTrue(positive.startsWith("MANTER  +3.70%"))
        assertTrue(negative.startsWith("VENDER  -4.10%"))
        assertEquals(
            RecommendationTone.POSITIVE,
            OverlayPresentation.recommendationHighlights(positive).single().tone,
        )
        assertEquals(
            RecommendationTone.NEGATIVE,
            OverlayPresentation.recommendationHighlights(negative).single().tone,
        )
        assertEquals(0xFF008443.toInt(), OverlayPresentation.POSITIVE_COLOR_ARGB)
        assertEquals(0xFFC62828.toInt(), OverlayPresentation.NEGATIVE_COLOR_ARGB)
    }

    @Test
    fun inconclusiveIsNeutralAndDoesNotProduceAColoredRange() {
        val message = OverlayPresentation.formatComparison(
            result(null, Recommendation.INCONCLUSIVO, reason = "dano equivalente"),
        )
        assertTrue(message.startsWith("INCONCLUSIVO"))
        assertTrue(OverlayPresentation.recommendationHighlights(message).isEmpty())
    }

    @Test
    fun petScreenColorsEveryScenarioAndShowsBestSlot() {
        val petComparison = PetComparison(
            scenarios = listOf(
                result("0.02", Recommendation.EQUIPAR, SourceId.PET_1),
                result("-0.03", Recommendation.VENDER, SourceId.PET_2),
                result("0.08", Recommendation.EQUIPAR, SourceId.PET_3),
            ),
            best = result("0.08", Recommendation.EQUIPAR, SourceId.PET_3),
        )

        val message = OverlayPresentation.formatPetComparison(petComparison)
        val highlights = OverlayPresentation.recommendationHighlights(message)

        assertEquals(3, highlights.size)
        assertEquals(
            listOf(
                RecommendationTone.POSITIVE,
                RecommendationTone.NEGATIVE,
                RecommendationTone.POSITIVE,
            ),
            highlights.map(RecommendationHighlight::tone),
        )
        assertTrue("Melhor substituição: Pet 3" in message)
        assertEquals(SourceId.PET_3, OverlayPresentation.initialPetSlot(petComparison))
    }

    @Test
    fun petScreenExplainsEachMissingLevelAndFallsBackSafelyWhenAllAreInconclusive() {
        val scenarios = listOf(SourceId.PET_1, SourceId.PET_2, SourceId.PET_3).map { id ->
            result(
                delta = null,
                recommendation = Recommendation.INCONCLUSIVO,
                sourceId = id,
                reason = "Nível atual ou do candidato não reconhecido; revise os valores.",
            )
        }
        val comparison = PetComparison(scenarios, best = null)
        val message = OverlayPresentation.formatPetComparison(comparison)

        assertEquals(3, "Nível atual".toRegex().findAll(message).count())
        assertTrue(message.endsWith("Melhor substituição: inconclusiva"))
        assertEquals(SourceId.PET_1, OverlayPresentation.initialPetSlot(comparison))
    }

    @Test
    fun onlyChangedStatsAreShownAndIgnoredStatsAreExplicit() {
        val message = OverlayPresentation.formatComparison(
            result("0.01", Recommendation.EQUIPAR).copy(
                changes = listOf(
                    StatChange("Melee Damage", BigDecimal("10"), BigDecimal("20"), true),
                    StatChange("Base Health", BigDecimal("100"), BigDecimal("200"), false),
                ),
            ),
        )

        assertTrue("Melee Damage: 10 → 20" in message)
        assertTrue("Base Health: 100 → 200 (ignorado na decisão)" in message)
    }

    private fun result(
        delta: String?,
        recommendation: Recommendation,
        sourceId: SourceId = SourceId.GLOVE,
        reason: String = "resultado",
    ) = ComparisonResult(
        recommendation = recommendation,
        reason = reason,
        damageBefore = BigDecimal("1000000"),
        damageAfter = delta?.let { value ->
            BigDecimal("1000000").multiply(BigDecimal.ONE.add(BigDecimal(value)))
        } ?: BigDecimal.ZERO,
        delta = delta?.let(::BigDecimal),
        sourceId = sourceId,
    )
}
