package com.joaodegrandi.forgemasterassistente.ocr

import com.joaodegrandi.forgemasterassistente.model.OcrTextLine
import com.joaodegrandi.forgemasterassistente.model.PanelType
import org.junit.Assert.assertEquals
import org.junit.Test

class PanelClassifierTest {
    @Test
    fun classifiesAllSupportedPanelsFromVisibleContext() {
        assertPanel(PanelType.FORGE_COMPARISON, "Equipped", "NEW!", "Sell", "Equip")
        assertPanel(PanelType.EQUIPMENT_DETAIL, "Equipped", "Black Hammer")
        assertPanel(PanelType.MOUNT_DETAIL, "Mounts", "Pig", "Upgrade")
        assertPanel(PanelType.PET_DETAIL, "Pets", "Kitsune", "Remove")
        assertPanel(PanelType.SKILLS, "Skills", "+21.2k Base Damage", "+170k Base Health")
        assertPanel(PanelType.TOTALS, "8.14m Total Damage", "17.2m Total Health")
        assertPanel(PanelType.UNKNOWN, "Battle 11-1", "PlayerOne")
    }

    @Test
    fun petsAndMountsBackgroundWordsDoNotDependOnSingularOrCapitalization() {
        assertPanel(PanelType.PET_DETAIL, "PETS")
        assertPanel(PanelType.PET_DETAIL, "pet")
        assertPanel(PanelType.MOUNT_DETAIL, "MOUNTS")
        assertPanel(PanelType.MOUNT_DETAIL, "mount")
    }

    @Test
    fun forgeComparisonTakesPriorityOverGenericEquippedDetail() {
        assertPanel(PanelType.FORGE_COMPARISON, "Equipped", "Black Belt", "NEW!", "Equip")
    }

    private fun assertPanel(expected: PanelType, vararg rawLines: String) {
        val lines = rawLines.mapIndexed { index, text ->
            OcrTextLine(text, 1f, index / 10f)
        }
        assertEquals(expected, PanelClassifier.classify(lines))
    }
}
