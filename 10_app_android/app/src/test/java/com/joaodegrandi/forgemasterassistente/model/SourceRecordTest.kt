package com.joaodegrandi.forgemasterassistente.model

import java.math.BigDecimal
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceRecordTest {
    @Test
    fun mainStatExpectationMatchesAllThirteenSources() {
        val healthOnly = setOf(SourceId.HEAD, SourceId.TORSO, SourceId.BOOT, SourceId.BELT)
        val damageOnly = setOf(SourceId.GLOVE, SourceId.NECKLACE, SourceId.RING)
        val both = setOf(
            SourceId.MOUNT,
            SourceId.PET_1,
            SourceId.PET_2,
            SourceId.PET_3,
            SourceId.SKILLS,
        )

        healthOnly.forEach { id ->
            assertTrue(completeSource(id).isComplete())
            assertFalse(completeSource(id).copy(baseHealth = NumericField()).isComplete())
        }
        damageOnly.forEach { id ->
            assertTrue(completeSource(id).isComplete())
            assertFalse(completeSource(id).copy(baseDamage = NumericField()).isComplete())
        }
        both.forEach { id ->
            assertTrue(completeSource(id).isComplete())
            assertFalse(completeSource(id).copy(baseDamage = NumericField()).isComplete())
            assertFalse(completeSource(id).copy(baseHealth = NumericField()).isComplete())
        }
    }

    @Test
    fun weaponRequiresDamageAndAcceptsHealthPresentOrAbsent() {
        val weapon = completeSource(SourceId.WEAPON)

        assertTrue(weapon.isComplete())
        assertTrue(weapon.copy(baseHealth = recognized("250")).isComplete())
        assertFalse(weapon.copy(baseDamage = NumericField()).isComplete())
        assertFalse(weapon.copy(baseHealth = NumericField()).isComplete())
    }

    @Test
    fun confidenceBoundaryAndEveryRelevantFieldAreEnforced() {
        val atBoundary = completeSource(SourceId.GLOVE).copy(
            baseDamage = recognized("100", 0.85f),
            subStats = listOf(subStat(StatType.DAMAGE, "12", 0.85f)),
            ocrConfidence = 0.85f,
        )

        assertTrue(atBoundary.isComplete())
        assertFalse(atBoundary.copy(ocrConfidence = 0.849f).isComplete())
        assertFalse(
            atBoundary.copy(baseDamage = recognized("100", 0.849f)).isComplete(),
        )
        assertFalse(
            atBoundary.copy(
                subStats = listOf(subStat(StatType.DAMAGE, "12", 0.849f)),
            ).isComplete(),
        )
    }

    @Test
    fun zeroOneAndTwoSubstatsAreValidButThreeAreRejected() {
        val source = completeSource(SourceId.GLOVE)
        assertTrue(source.copy(subStats = emptyList()).isComplete())
        assertTrue(source.copy(subStats = listOf(subStat(StatType.DAMAGE, "10"))).isComplete())
        assertTrue(
            source.copy(
                subStats = listOf(
                    subStat(StatType.DAMAGE, "10"),
                    subStat(StatType.CRITICAL_CHANCE, "5"),
                ),
            ).isComplete(),
        )
        assertThrows(IllegalArgumentException::class.java) {
            source.copy(
                subStats = listOf(
                    subStat(StatType.DAMAGE, "10"),
                    subStat(StatType.CRITICAL_CHANCE, "5"),
                    subStat(StatType.ATTACK_SPEED, "3"),
                ),
            )
        }
    }

    @Test
    fun skillsNeverAcceptsSubstatsAndCompleteBuildRequiresEverySource() {
        assertThrows(IllegalArgumentException::class.java) {
            completeSource(SourceId.SKILLS).copy(
                subStats = listOf(subStat(StatType.DAMAGE, "10")),
            )
        }
        val completeBuild = BuildState(SourceId.entries.map(::completeSource))
        assertTrue(completeBuild.isComplete())
        assertFalse(
            completeBuild.copy(
                sources = completeBuild.sources.filterNot { it.id == SourceId.PET_3 },
            ).isComplete(),
        )
    }

    private fun completeSource(id: SourceId): SourceRecord {
        val expectation = id.mainStatExpectation()
        return SourceRecord(
            id = id,
            name = id.name,
            level = 1,
            baseDamage = when (expectation.damage) {
                FieldExpectation.REQUIRED -> recognized("100")
                FieldExpectation.ABSENT,
                FieldExpectation.OPTIONAL,
                -> NumericField.expectedAbsent()
            },
            baseHealth = when (expectation.health) {
                FieldExpectation.REQUIRED -> recognized("200")
                FieldExpectation.ABSENT,
                FieldExpectation.OPTIONAL,
                -> NumericField.expectedAbsent()
            },
            ocrConfidence = 1f,
        )
    }

    private fun recognized(value: String, confidence: Float = 1f) =
        NumericField.recognized(BigDecimal(value), confidence = confidence)

    private fun subStat(type: StatType, value: String, confidence: Float = 1f) =
        SubStat(type, value, "+$value% ${type.name}", confidence)
}
