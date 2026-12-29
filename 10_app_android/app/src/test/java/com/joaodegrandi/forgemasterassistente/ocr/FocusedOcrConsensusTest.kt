package com.joaodegrandi.forgemasterassistente.ocr

import com.joaodegrandi.forgemasterassistente.model.PanelType
import com.joaodegrandi.forgemasterassistente.model.SourceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocusedOcrConsensusTest {
    @Test
    fun acceptsBlackHammerVariantsWhenTwoReadsProveWeaponSlot() {
        val selected = FocusedOcrConsensus.selectName(
            listOf(
                candidate("Quantum) 8lbck kammer", 0.91f),
                candidate("Ouantum) Black iammer", 0.90f),
                candidate("[Quantum] Black Hammer", 0.88f),
                candidate("[Quantum] Black Hammer", 0.87f),
            ),
        )

        assertEquals("[Quantum] Black Hammer", selected?.raw)
        assertEquals(0.87f, selected?.confidence)
    }

    @Test
    fun acceptsSwordAndShieldVariantsByRepeatedExactWeaponWordWithoutFuzzyGuessing() {
        val selected = FocusedOcrConsensus.selectName(
            listOf(
                candidate("Quantun Elbck Sword & Shietd", 0.82f),
                candidate("Quantuj Black Sword & Shield", 0.86f),
                candidate("[Quantum] Black Sword & Shield", 0.84f),
                candidate("IQuantum] Black Sword & Shield", 0.83f),
            ),
        )

        assertEquals("[Quantum] Black Sword & Shield", selected?.raw)
        assertEquals(0.82f, selected?.confidence)
    }

    @Test
    fun rejectsUnrelatedOcrGuessesWithoutExactAgreementOrKnownSlotWord() {
        assertNull(
            FocusedOcrConsensus.selectName(
                listOf(candidate("OYANTUJ PROBABITTY", 0.9f), candidate("Quantum Probability", 0.9f)),
            ),
        )
    }

    @Test
    fun learnedExactNameCanSupplyConsensusButExplicitRingStillWins() {
        val learned = mapOf("phase shift" to SourceId.GLOVE, "probability ring" to SourceId.WEAPON)
        assertEquals(
            "Phase Shift",
            FocusedOcrConsensus.selectName(
                listOf(candidate("Phase Shift", 0.9f), candidate("Phase Shift", 0.8f)),
                learned,
            )?.raw,
        )
        assertEquals(
            SourceId.RING,
            com.joaodegrandi.forgemasterassistente.parser.EquipmentSlotDetector.detect(
                "Probability Ring",
                learned,
            ),
        )
    }

    @Test
    fun levelConsensusHandlesObservedPetAndMountReadsButRejectsAmbiguity() {
        assertEquals(1, FocusedOcrConsensus.selectLevel(listOf("Lv.1", "Lv 1", "L1")))
        assertEquals(57, FocusedOcrConsensus.selectLevel(listOf("Lv.57", "Lv 57", "57")))
        assertEquals(109, FocusedOcrConsensus.selectLevel(listOf("Lu.109", "L 109", "109")))
        assertNull(FocusedOcrConsensus.selectLevel(listOf("Lv.1", "Lv.7")))
        assertNull(FocusedOcrConsensus.selectLevel(listOf("level one", "LVT")))
    }

    @Test
    fun contextualLevelOneIsLimitedToPetAndMountPanels() {
        assertEquals(1, FocusedOcrConsensus.contextualLevelOne(PanelType.PET_DETAIL, listOf("Lv.1")))
        assertEquals(1, FocusedOcrConsensus.contextualLevelOne(PanelType.MOUNT_DETAIL, listOf("LVT")))
        assertNull(
            FocusedOcrConsensus.contextualLevelOne(PanelType.EQUIPMENT_DETAIL, listOf("Lv.1")),
        )
    }

    @Test
    fun parsesRarityAndNameWithoutIncludingBrackets() {
        assertEquals(
            "Quantum" to "Black Hammer",
            FocusedOcrConsensus.parseSourceName("[Quantum] Black Hammer"),
        )
        assertEquals("" to "Gravity Gloves", FocusedOcrConsensus.parseSourceName("Gravity Gloves"))
    }

    private fun candidate(raw: String, confidence: Float) = FocusedNameCandidate(raw, confidence)
}
