package com.joaodegrandi.forgemasterassistente.scoring

import com.joaodegrandi.forgemasterassistente.model.BuildState
import com.joaodegrandi.forgemasterassistente.model.NumericField
import com.joaodegrandi.forgemasterassistente.model.SourceId
import com.joaodegrandi.forgemasterassistente.model.SourceRecord
import com.joaodegrandi.forgemasterassistente.model.StatType
import com.joaodegrandi.forgemasterassistente.model.SubStat
import com.joaodegrandi.forgemasterassistente.model.WeaponMode
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class DamageCalculatorTest {
    @Test
    fun appliesOnlyCriticalAndDoubleCapsAndUsesActiveWeaponMode() {
        val build = BuildState(
            listOf(
                damageSource(
                    SourceId.GLOVE,
                    "100",
                    listOf(StatType.DAMAGE to "50", StatType.ATTACK_SPEED to "100"),
                ),
                damageSource(
                    SourceId.NECKLACE,
                    "0",
                    listOf(StatType.DOUBLE_CHANCE to "150", StatType.CRITICAL_CHANCE to "150"),
                ),
                damageSource(
                    SourceId.RING,
                    "0",
                    listOf(StatType.CRITICAL_DAMAGE to "80", StatType.MELEE_DAMAGE to "200"),
                ),
                damageSource(
                    SourceId.WEAPON,
                    "0",
                    listOf(StatType.RANGED_DAMAGE to "50"),
                ),
            ),
        )

        assertDecimal("3600", DamageCalculator.calculate(build, WeaponMode.MELEE).totalDamage)
        assertDecimal("1800", DamageCalculator.calculate(build, WeaponMode.RANGED).totalDamage)
    }

    @Test
    fun sumsBaseDamageFromEveryApplicableSource() {
        val build = BuildState(
            listOf(
                damageSource(SourceId.GLOVE, "100"),
                damageSource(SourceId.RING, "250"),
            ),
        )

        assertDecimal("350", DamageCalculator.calculate(build, WeaponMode.MELEE).totalDamage)
    }

    @Test
    fun canonicalGoldenFormulaMatchesMeleeAndRangedValues() {
        val build = BuildState(
            listOf(
                damageSource(
                    SourceId.WEAPON,
                    "100",
                    listOf(
                        StatType.DAMAGE to "15",
                        StatType.ATTACK_SPEED to "40",
                    ),
                ),
                damageSource(
                    SourceId.GLOVE,
                    "0",
                    listOf(
                        StatType.DOUBLE_CHANCE to "20",
                        StatType.CRITICAL_CHANCE to "12",
                    ),
                ),
                damageSource(
                    SourceId.RING,
                    "0",
                    listOf(
                        StatType.CRITICAL_DAMAGE to "80",
                        StatType.MELEE_DAMAGE to "50",
                    ),
                ),
                damageSource(
                    SourceId.NECKLACE,
                    "0",
                    listOf(StatType.RANGED_DAMAGE to "15"),
                ),
            ),
        )

        assertDecimal("324.576", DamageCalculator.calculate(build, WeaponMode.MELEE).totalDamage)
        assertDecimal("248.8416", DamageCalculator.calculate(build, WeaponMode.RANGED).totalDamage)
    }

    @Test
    fun baseCriticalDamageIsTwentyPercentAndNeedsCriticalChance() {
        val fullCrit = BuildState(
            listOf(damageSource(SourceId.WEAPON, "100", listOf(StatType.CRITICAL_CHANCE to "100"))),
        )
        val criticalDamageWithoutChance = BuildState(
            listOf(damageSource(SourceId.WEAPON, "100", listOf(StatType.CRITICAL_DAMAGE to "500"))),
        )

        assertDecimal("120", DamageCalculator.calculate(fullCrit, WeaponMode.MELEE).totalDamage)
        assertDecimal(
            "100",
            DamageCalculator.calculate(criticalDamageWithoutChance, WeaponMode.MELEE).totalDamage,
        )
    }

    @Test
    fun chanceCapsAtOneHundredButOtherDamageFactorsDoNotCap() {
        fun withChance(type: StatType, value: String) = BuildState(
            listOf(damageSource(SourceId.WEAPON, "100", listOf(type to value))),
        )
        assertDecimal(
            "198",
            DamageCalculator.calculate(
                withChance(StatType.DOUBLE_CHANCE, "98"),
                WeaponMode.MELEE,
            ).totalDamage,
        )
        assertDecimal(
            "200",
            DamageCalculator.calculate(
                withChance(StatType.DOUBLE_CHANCE, "100"),
                WeaponMode.MELEE,
            ).totalDamage,
        )
        assertDecimal(
            "200",
            DamageCalculator.calculate(
                withChance(StatType.DOUBLE_CHANCE, "101"),
                WeaponMode.MELEE,
            ).totalDamage,
        )
        assertDecimal(
            "119.8",
            DamageCalculator.calculate(
                withChance(StatType.CRITICAL_CHANCE, "99"),
                WeaponMode.MELEE,
            ).totalDamage,
        )
        assertDecimal(
            "120",
            DamageCalculator.calculate(
                withChance(StatType.CRITICAL_CHANCE, "100"),
                WeaponMode.MELEE,
            ).totalDamage,
        )
        assertDecimal(
            "120",
            DamageCalculator.calculate(
                withChance(StatType.CRITICAL_CHANCE, "101"),
                WeaponMode.MELEE,
            ).totalDamage,
        )

        val uncapped = BuildState(
            listOf(
                damageSource(
                    SourceId.WEAPON,
                    "100",
                    listOf(StatType.DAMAGE to "150", StatType.ATTACK_SPEED to "200"),
                ),
                damageSource(SourceId.GLOVE, "0", listOf(StatType.MELEE_DAMAGE to "300")),
            ),
        )
        assertDecimal("3000", DamageCalculator.calculate(uncapped, WeaponMode.MELEE).totalDamage)
    }

    @Test
    fun survivalAndSkillStatsNeverChangeDamage() {
        val ignored = listOf(
            StatType.LIFESTEAL,
            StatType.BLOCK,
            StatType.HEALTH_REGEN,
            StatType.SKILL_DAMAGE,
            StatType.SKILL_COOLDOWN,
            StatType.HEALTH,
        )
        val ids = listOf(SourceId.WEAPON, SourceId.GLOVE, SourceId.RING)
        val build = BuildState(
            ignored.chunked(2).mapIndexed { index, stats ->
                damageSource(
                    ids[index],
                    if (index == 0) "100" else "0",
                    stats.map { it to "999" },
                ).copy(baseHealth = NumericField.recognized(BigDecimal("999999")))
            },
        )

        assertDecimal("100", DamageCalculator.calculate(build, WeaponMode.MELEE).totalDamage)
        assertDecimal("100", DamageCalculator.calculate(build, WeaponMode.RANGED).totalDamage)
    }

    private fun damageSource(
        id: SourceId,
        damage: String,
        stats: List<Pair<StatType, String>> = emptyList(),
    ) = SourceRecord(
        id = id,
        baseDamage = NumericField.recognized(BigDecimal(damage)),
        baseHealth = NumericField.expectedAbsent(),
        subStats = stats.map { (type, value) ->
            SubStat(type, value, "+$value% ${type.name}", 1f)
        },
        ocrConfidence = 1f,
    )

    private fun assertDecimal(expected: String, actual: BigDecimal) {
        assertEquals(0, BigDecimal(expected).compareTo(actual))
    }
}
