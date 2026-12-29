package com.joaodegrandi.forgemasterassistente.parser

import com.joaodegrandi.forgemasterassistente.model.StatType
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatParserTest {
    @Test
    fun parsesPlainAndAbbreviatedNumbers() {
        assertDecimal("291000", StatParser.parseAbbreviatedNumber("291k"))
        assertDecimal("8140000", StatParser.parseAbbreviatedNumber("8.14m"))
        assertDecimal("1500000000", StatParser.parseAbbreviatedNumber("1,5B"))
        assertDecimal("42", StatParser.parseAbbreviatedNumber("+42"))
        assertNull(StatParser.parseAbbreviatedNumber("8.14 trillion"))
        assertDecimal("0", StatParser.parseAbbreviatedNumber("0"))
        assertDecimal("8140000", StatParser.parseAbbreviatedNumber(" 8.14 M "))
        assertNull(StatParser.parseAbbreviatedNumber("-42"))
        assertNull(StatParser.parseAbbreviatedNumber("1.2.3m"))
    }

    @Test
    fun parsesPercentLevelAndKnownSubstats() {
        assertDecimal("43.3", StatParser.parsePercent("+43,3%"))
        assertEquals(105, StatParser.parseLevel("Lv. 105"))
        assertEquals(57, StatParser.parseLevel("Lv,57"))

        val subStat = StatParser.parseSubStat("+19.2% Melee Damage", 0.93f)
        assertEquals(StatType.MELEE_DAMAGE, subStat?.type)
        assertEquals("19.2", subStat?.percentValue)
        assertEquals(0.93f, subStat?.confidence)
        assertNull(StatParser.parseSubStat("+12% Power", 1f))
        assertEquals(
            StatType.BLOCK,
            StatParser.parseSubStat("+4.83% Block Chance", 1f)?.type,
        )
        assertNull(StatParser.parseSubStat("12% Damage", 1f))
        assertNull(StatParser.parseSubStat("-12% Damage", 1f))
    }

    @Test
    fun recognizesEveryDocumentedSubstatAndAlias() {
        val cases = mapOf(
            "Critical Chance" to StatType.CRITICAL_CHANCE,
            "Crit Chance" to StatType.CRITICAL_CHANCE,
            "Critical Damage" to StatType.CRITICAL_DAMAGE,
            "Crit Damage" to StatType.CRITICAL_DAMAGE,
            "Double Chance" to StatType.DOUBLE_CHANCE,
            "Damage" to StatType.DAMAGE,
            "Melee Damage" to StatType.MELEE_DAMAGE,
            "Ranged Damage" to StatType.RANGED_DAMAGE,
            "Attack Speed" to StatType.ATTACK_SPEED,
            "Lifesteal" to StatType.LIFESTEAL,
            "Life Steal" to StatType.LIFESTEAL,
            "Block Chance" to StatType.BLOCK,
            "Health Regen" to StatType.HEALTH_REGEN,
            "Health Regeneration" to StatType.HEALTH_REGEN,
            "Skill Damage" to StatType.SKILL_DAMAGE,
            "Skill Cooldown" to StatType.SKILL_COOLDOWN,
            "Health" to StatType.HEALTH,
        )

        cases.forEach { (raw, expected) ->
            assertEquals(raw, expected, StatParser.parseSubStat("+12.5% $raw", 1f)?.type)
        }
    }

    @Test
    fun parsesOnlyObservedLevelFormats() {
        assertEquals(1, StatParser.parseLevel("Lv.1"))
        assertEquals(57, StatParser.parseLevel("LV 57"))
        assertEquals(109, StatParser.parseLevel("Lv,109"))
        assertNull(StatParser.parseLevel("LVT"))
        assertNull(StatParser.parseLevel("Level 57"))
    }

    @Test
    fun parsesSkillsBanner() {
        val values = StatParser.parseSkillsBanner("+655k Base Damage   +1.56m Base Health")
        assertDecimal("655000", values?.damage)
        assertDecimal("1560000", values?.health)
        assertNull(StatParser.parseSkillsBanner("+655k Base Damage"))
    }

    private fun assertDecimal(expected: String, actual: BigDecimal?) {
        assertEquals(0, BigDecimal(expected).compareTo(actual))
    }
}
