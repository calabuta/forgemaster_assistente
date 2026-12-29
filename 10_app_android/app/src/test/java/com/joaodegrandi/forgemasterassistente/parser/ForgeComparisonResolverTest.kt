package com.joaodegrandi.forgemasterassistente.parser

import com.joaodegrandi.forgemasterassistente.model.BuildState
import com.joaodegrandi.forgemasterassistente.model.SourceId
import com.joaodegrandi.forgemasterassistente.model.SourceRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForgeComparisonResolverTest {
    @Test
    fun realWeaponPairResolvesWithoutManualSlotSelection() {
        val result = resolve("Black Hammer", "Black Sword & Shield")

        assertEquals(SourceId.WEAPON, result.sourceId)
        assertFalse(result.hasConflict)
        assertEquals(listOf("Black Hammer", "Black Sword & Shield"), result.namesToLearn)
    }

    @Test
    fun realGlovePairsResolveFromEitherKnownName() {
        assertEquals(
            SourceId.GLOVE,
            resolve("Grip of Torment", "[Multiverse] Impulse").sourceId,
        )
        assertEquals(
            SourceId.GLOVE,
            resolve("Unknown Equipped", "Gravity Gloves").sourceId,
        )
        assertEquals(
            SourceId.GLOVE,
            resolve("Grip of Torment", "Unknown Candidate").sourceId,
        )
    }

    @Test
    fun savedEquippedNameSafelyDefinesAnUnknownCandidateSlot() {
        val build = BuildState(listOf(SourceRecord(SourceId.WEAPON, name = "Thunder Maul")))
        val result = ForgeComparisonResolver.resolve(
            equippedName = "[Mythic] Thunder Maul",
            candidateName = "Phase Blade",
            build = build.copy(
                sources = listOf(SourceRecord(SourceId.WEAPON, name = "Thunder Maul")),
            ),
        )

        // Rarity is removed by OCR before this resolver; use the exact persisted display name.
        assertNull(result.sourceId)
        val exactResult = ForgeComparisonResolver.resolve(
            equippedName = "Thunder Maul",
            candidateName = "Phase Blade",
            build = build,
        )
        assertEquals(SourceId.WEAPON, exactResult.sourceId)
        assertEquals(listOf("Thunder Maul", "Phase Blade"), exactResult.namesToLearn)
    }

    @Test
    fun learnedExactEquippedNameDefinesUnknownCandidate() {
        val result = ForgeComparisonResolver.resolve(
            equippedName = "Phase Shift",
            candidateName = "Dark Matter",
            build = BuildState(),
            learnedNames = mapOf("phase shift" to SourceId.GLOVE),
        )

        assertEquals(SourceId.GLOVE, result.sourceId)
        assertFalse(result.hasConflict)
        assertEquals(listOf("Phase Shift", "Dark Matter"), result.namesToLearn)
    }

    @Test
    fun differentExplicitSlotsRemainConflictingAndAreNeverLearned() {
        val result = resolve("Grip of Torment", "Probability Ring")

        assertNull(result.sourceId)
        assertTrue(result.hasConflict)
        assertTrue(result.namesToLearn.isEmpty())
    }

    @Test
    fun savedSlotStillReportsExplicitCandidateConflict() {
        val result = ForgeComparisonResolver.resolve(
            equippedName = "Phase Shift",
            candidateName = "Probability Ring",
            build = BuildState(listOf(SourceRecord(SourceId.GLOVE, name = "Phase Shift"))),
        )

        assertEquals(SourceId.GLOVE, result.sourceId)
        assertTrue(result.hasConflict)
        assertTrue(result.namesToLearn.isEmpty())
    }

    @Test
    fun twoUnknownNamesStayInconclusive() {
        val result = resolve("Alpha", "Beta")
        assertNull(result.sourceId)
        assertTrue(result.namesToLearn.isEmpty())
    }

    private fun resolve(equipped: String, candidate: String) =
        ForgeComparisonResolver.resolve(equipped, candidate, BuildState())
}
