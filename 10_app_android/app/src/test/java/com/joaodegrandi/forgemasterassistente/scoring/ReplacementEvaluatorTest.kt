package com.joaodegrandi.forgemasterassistente.scoring

import com.joaodegrandi.forgemasterassistente.model.BuildState
import com.joaodegrandi.forgemasterassistente.model.NumericField
import com.joaodegrandi.forgemasterassistente.model.Recommendation
import com.joaodegrandi.forgemasterassistente.model.SourceId
import com.joaodegrandi.forgemasterassistente.model.SourceRecord
import com.joaodegrandi.forgemasterassistente.model.StatType
import com.joaodegrandi.forgemasterassistente.model.SubStat
import com.joaodegrandi.forgemasterassistente.model.WeaponMode
import java.math.BigDecimal
import java.math.MathContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplacementEvaluatorTest {
    @Test
    fun recommendsEquipSellOrInconclusiveFromUnroundedDamage() {
        val build = BuildState(listOf(glove("100")))

        assertEquals(
            Recommendation.EQUIPAR,
            ReplacementEvaluator.compare(build, SourceId.GLOVE, glove("100.0001"), WeaponMode.MELEE)
                .recommendation,
        )
        assertEquals(
            Recommendation.VENDER,
            ReplacementEvaluator.compare(build, SourceId.GLOVE, glove("99.9999"), WeaponMode.MELEE)
                .recommendation,
        )
        val equal = ReplacementEvaluator.compare(
            build,
            SourceId.GLOVE,
            glove("100"),
            WeaponMode.MELEE,
        )
        assertEquals(Recommendation.INCONCLUSIVO, equal.recommendation)
        assertEquals("dano equivalente", equal.reason)
        assertEquals(0, BigDecimal.ZERO.compareTo(equal.delta))
    }

    @Test
    fun rejectsMissingLowConfidenceOrZeroBaseDamage() {
        val build = BuildState(listOf(glove("100")))
        val unsafe = glove("110").copy(
            baseDamage = NumericField.recognized(BigDecimal("110"), confidence = 0.84f),
        )

        assertEquals(
            Recommendation.INCONCLUSIVO,
            ReplacementEvaluator.compare(build, SourceId.GLOVE, unsafe, WeaponMode.MELEE)
                .recommendation,
        )
        val zeroBuild = BuildState(listOf(glove("0")))
        val zeroResult = ReplacementEvaluator.compare(
            zeroBuild,
            SourceId.GLOVE,
            glove("1"),
            WeaponMode.MELEE,
        )
        assertEquals(Recommendation.INCONCLUSIVO, zeroResult.recommendation)
        assertNull(zeroResult.delta)
    }

    @Test
    fun ignoresInactiveWeaponDamageType() {
        val current = glove("100", StatType.RANGED_DAMAGE to "50")
        val candidate = glove("100", StatType.MELEE_DAMAGE to "50")
        val build = BuildState(listOf(current))

        assertEquals(
            Recommendation.EQUIPAR,
            ReplacementEvaluator.compare(build, SourceId.GLOVE, candidate, WeaponMode.MELEE)
                .recommendation,
        )
        assertEquals(
            Recommendation.VENDER,
            ReplacementEvaluator.compare(build, SourceId.GLOVE, candidate, WeaponMode.RANGED)
                .recommendation,
        )
    }

    @Test
    fun evaluatesAllThreePetReplacementScenarios() {
        val build = BuildState(
            listOf(
                pet(SourceId.PET_1, "100"),
                pet(SourceId.PET_2, "200"),
                pet(SourceId.PET_3, "300"),
            ),
        )

        val result = ReplacementEvaluator.comparePet(
            build,
            pet(SourceId.PET_1, "250"),
            WeaponMode.MELEE,
        )

        assertEquals(3, result.scenarios.size)
        assertEquals(SourceId.PET_1, result.best?.sourceId)
        assertEquals(Recommendation.EQUIPAR, result.scenarios[0].recommendation)
        assertEquals(Recommendation.EQUIPAR, result.scenarios[1].recommendation)
        assertEquals(Recommendation.VENDER, result.scenarios[2].recommendation)
    }

    @Test
    fun normalizesCandidateForEachPetLevelUsingItsOwnBaseValues() {
        val candidate = pet(
            SourceId.PET_1,
            damage = "28.5",
            level = 1,
            name = "Candidate With Different Base",
            health = "67.2",
        )
        val build = BuildState(
            listOf(
                pet(SourceId.PET_1, "29.7", level = 5, name = "Pet A", health = "69.9"),
                pet(SourceId.PET_2, "76.4", level = 100, name = "Pet B", health = "179.9"),
            ),
        )

        val forPet1 = ReplacementEvaluator.normalizedCandidateForReplacement(
            build,
            SourceId.PET_1,
            candidate,
        )!!
        val forPet2 = ReplacementEvaluator.normalizedCandidateForReplacement(
            build,
            SourceId.PET_2,
            candidate,
        )!!

        assertEquals(5, forPet1.level)
        assertEquals(100, forPet2.level)
        assertEquals("Candidate With Different Base", forPet1.name)
        assertDecimalEquals(
            BigDecimal("28.5").multiply(
                BigDecimal("1.01").pow(4, MathContext.DECIMAL128),
                MathContext.DECIMAL128,
            ),
            forPet1.baseDamage.decimalOrNull()!!,
        )
        assertDecimalEquals(
            BigDecimal("28.5").multiply(
                BigDecimal("1.01").pow(99, MathContext.DECIMAL128),
                MathContext.DECIMAL128,
            ),
            forPet2.baseDamage.decimalOrNull()!!,
        )
    }

    @Test
    fun keepsHigherLevelBagCandidateAndProjectsCurrentSourceUp() {
        val current = pet(
            SourceId.PET_1,
            damage = "29.7",
            level = 5,
            name = "Current Pet",
            health = "69.9",
        )
        val candidate = pet(
            SourceId.PET_1,
            damage = "76.4",
            level = 100,
            name = "Higher Bag Pet",
            health = "179.9",
        )
        val result = ReplacementEvaluator.compare(
            BuildState(listOf(current)),
            SourceId.PET_1,
            candidate,
            WeaponMode.MELEE,
        )

        assertEquals(100, result.normalizedLevel)
        assertDecimalEquals(
            BigDecimal("29.7").multiply(
                BigDecimal("1.01").pow(95, MathContext.DECIMAL128),
                MathContext.DECIMAL128,
            ),
            result.damageBefore,
        )
        assertDecimalEquals(BigDecimal("76.4"), result.damageAfter)
    }

    @Test
    fun normalizesMountWithPointSixPercentCompoundGrowth() {
        val current = SourceRecord(
            id = SourceId.MOUNT,
            name = "Current Mount",
            level = 57,
            baseDamage = NumericField.recognized(BigDecimal("307")),
            baseHealth = NumericField.recognized(BigDecimal("2460")),
            ocrConfidence = 1f,
        )
        val candidate = SourceRecord(
            id = SourceId.MOUNT,
            name = "Different Mount",
            level = 1,
            baseDamage = NumericField.recognized(BigDecimal("220")),
            baseHealth = NumericField.recognized(BigDecimal("1760")),
            ocrConfidence = 1f,
        )

        val normalized = ReplacementEvaluator.normalizedCandidateForReplacement(
            BuildState(listOf(current)),
            SourceId.MOUNT,
            candidate,
        )!!

        assertEquals(57, normalized.level)
        assertEquals("Different Mount", normalized.name)
        assertDecimalEquals(
            BigDecimal("220").multiply(
                BigDecimal("1.006").pow(56, MathContext.DECIMAL128),
                MathContext.DECIMAL128,
            ),
            normalized.baseDamage.decimalOrNull()!!,
        )
        assertDecimalEquals(
            BigDecimal("1760").multiply(
                BigDecimal("1.006").pow(56, MathContext.DECIMAL128),
                MathContext.DECIMAL128,
            ),
            normalized.baseHealth.decimalOrNull()!!,
        )
    }

    @Test
    fun requiresLevelsForPetAndMountNormalization() {
        val current = pet(SourceId.PET_1, "100", level = null)
        val candidate = pet(SourceId.PET_1, "110", level = 1)

        val result = ReplacementEvaluator.compare(
            BuildState(listOf(current)),
            SourceId.PET_1,
            candidate,
            WeaponMode.MELEE,
        )

        assertEquals(Recommendation.INCONCLUSIVO, result.recommendation)
        assertNull(result.delta)
    }

    @Test
    fun rejectsMissingOrIncompleteCurrentSourceAndAcceptsExactConfidenceBoundary() {
        val missing = ReplacementEvaluator.compare(
            BuildState(),
            SourceId.GLOVE,
            glove("110"),
            WeaponMode.MELEE,
        )
        assertEquals(Recommendation.INCONCLUSIVO, missing.recommendation)
        assertNull(missing.delta)

        val incompleteCurrent = glove("100").copy(baseDamage = NumericField())
        assertEquals(
            Recommendation.INCONCLUSIVO,
            ReplacementEvaluator.compare(
                BuildState(listOf(incompleteCurrent)),
                SourceId.GLOVE,
                glove("110"),
                WeaponMode.MELEE,
            ).recommendation,
        )

        val atBoundary = glove("110").copy(
            baseDamage = NumericField.recognized(BigDecimal("110"), confidence = 0.85f),
            ocrConfidence = 0.85f,
        )
        assertEquals(
            Recommendation.EQUIPAR,
            ReplacementEvaluator.compare(
                BuildState(listOf(glove("100"))),
                SourceId.GLOVE,
                atBoundary,
                WeaponMode.MELEE,
            ).recommendation,
        )
    }

    @Test
    fun completePetComparisonUsesIndependentTargetLevelForEverySlot() {
        val build = BuildState(
            listOf(
                pet(SourceId.PET_1, "29.7", level = 5, name = "Pet A", health = "69.9"),
                pet(SourceId.PET_2, "76.4", level = 100, name = "Pet B", health = "179.9"),
                pet(SourceId.PET_3, "28.5", level = 1, name = "Pet C", health = "67.2"),
            ),
        )
        val candidate = pet(
            SourceId.PET_1,
            "30",
            level = 2,
            name = "Candidate With Own Base",
            health = "80",
        )

        val result = ReplacementEvaluator.comparePet(build, candidate, WeaponMode.MELEE)

        assertEquals(listOf(5, 100, 2), result.scenarios.map { it.normalizedLevel })
        assertTrue(result.scenarios.all { it.delta != null })
        assertNotNull(result.best)
    }

    @Test
    fun oneMissingActivePetLevelDoesNotInvalidateOtherScenarios() {
        val build = BuildState(
            listOf(
                pet(SourceId.PET_1, "100", level = 5),
                pet(SourceId.PET_2, "200", level = null),
                pet(SourceId.PET_3, "300", level = 10),
            ),
        )

        val result = ReplacementEvaluator.comparePet(
            build,
            pet(SourceId.PET_1, "250", level = 3),
            WeaponMode.MELEE,
        )

        assertNotNull(result.scenarios[0].delta)
        assertNull(result.scenarios[1].delta)
        assertNotNull(result.scenarios[2].delta)
        assertNotNull(result.best)
    }

    @Test
    fun missingCandidateLevelMakesAllPetScenariosInconclusive() {
        val build = BuildState(
            listOf(
                pet(SourceId.PET_1, "100", level = 1),
                pet(SourceId.PET_2, "200", level = 5),
                pet(SourceId.PET_3, "300", level = 100),
            ),
        )

        val result = ReplacementEvaluator.comparePet(
            build,
            pet(SourceId.PET_1, "250", level = null),
            WeaponMode.MELEE,
        )

        assertTrue(result.scenarios.all { it.recommendation == Recommendation.INCONCLUSIVO })
        assertTrue(result.scenarios.all { it.delta == null })
        assertNull(result.best)
    }

    @Test
    fun missingOnePetSlotKeepsExistingPetScenariosComparable() {
        val build = BuildState(
            listOf(
                pet(SourceId.PET_1, "100", level = 1),
                pet(SourceId.PET_3, "300", level = 1),
            ),
        )

        val result = ReplacementEvaluator.comparePet(
            build,
            pet(SourceId.PET_1, "250", level = 1),
            WeaponMode.MELEE,
        )

        assertNotNull(result.scenarios[0].delta)
        assertNull(result.scenarios[1].delta)
        assertNotNull(result.scenarios[2].delta)
    }

    @Test
    fun higherLevelMountCandidateIsNeverReduced() {
        val current = SourceRecord(
            id = SourceId.MOUNT,
            name = "Current",
            level = 1,
            baseDamage = NumericField.recognized(BigDecimal("220")),
            baseHealth = NumericField.recognized(BigDecimal("1760")),
            ocrConfidence = 1f,
        )
        val candidate = current.copy(name = "Bag", level = 57, baseDamage = NumericField.recognized(BigDecimal("307")))

        val result = ReplacementEvaluator.compare(
            BuildState(listOf(current)),
            SourceId.MOUNT,
            candidate,
            WeaponMode.MELEE,
        )

        assertEquals(57, result.normalizedLevel)
        assertDecimalEquals(BigDecimal("307"), result.damageAfter)
        assertTrue(result.damageBefore > BigDecimal("220"))
    }

    @Test
    fun normalizationAtEqualLevelPreservesIdentityAndSubstats() {
        val candidate = pet(
            SourceId.PET_1,
            "76.4",
            level = 100,
            name = "Kitsune",
            health = "179.9",
        ).copy(
            rarity = "Multiverse",
            subStats = listOf(SubStat(StatType.MELEE_DAMAGE, "45.2", "+45.2% Melee Damage", 1f)),
        )
        val normalized = ReplacementEvaluator.normalizedCandidateForReplacement(
            BuildState(listOf(pet(SourceId.PET_1, "70", level = 100))),
            SourceId.PET_1,
            candidate,
        )

        assertEquals(candidate, normalized)
    }

    @Test
    fun changedStatsAreCompleteOmitUnchangedAndMarkIgnoredValues() {
        val current = glove("100", StatType.RANGED_DAMAGE to "50")
        val candidate = glove("120", StatType.LIFESTEAL to "10")
        val result = ReplacementEvaluator.compare(
            BuildState(listOf(current)),
            SourceId.GLOVE,
            candidate,
            WeaponMode.MELEE,
        )

        val changes = result.changes.associateBy { it.label }
        assertEquals(setOf("Base Damage", "Ranged Damage", "Lifesteal"), changes.keys)
        assertTrue(changes.getValue("Base Damage").affectsDecision)
        assertFalse(changes.getValue("Ranged Damage").affectsDecision)
        assertFalse(changes.getValue("Lifesteal").affectsDecision)
        assertFalse("Melee Damage" in changes)
    }

    private fun glove(
        damage: String,
        stat: Pair<StatType, String>? = null,
    ) = SourceRecord(
        id = SourceId.GLOVE,
        baseDamage = NumericField.recognized(BigDecimal(damage)),
        baseHealth = NumericField.expectedAbsent(),
        subStats = listOfNotNull(stat?.let { (type, value) ->
            SubStat(type, value, "+$value% ${type.name}", 1f)
        }),
        ocrConfidence = 1f,
    )

    private fun pet(
        id: SourceId,
        damage: String,
        level: Int? = 1,
        name: String = "Pet",
        health: String = "1",
    ) = SourceRecord(
        id = id,
        name = name,
        level = level,
        baseDamage = NumericField.recognized(BigDecimal(damage)),
        baseHealth = NumericField.recognized(BigDecimal(health)),
        ocrConfidence = 1f,
    )

    private fun assertDecimalEquals(expected: BigDecimal, actual: BigDecimal) {
        assertEquals(0, expected.compareTo(actual))
    }
}
