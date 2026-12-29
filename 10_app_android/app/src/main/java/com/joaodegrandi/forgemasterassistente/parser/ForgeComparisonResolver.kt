package com.joaodegrandi.forgemasterassistente.parser

import com.joaodegrandi.forgemasterassistente.model.BuildState
import com.joaodegrandi.forgemasterassistente.model.SourceId

data class ForgeSlotResolution(
    val sourceId: SourceId?,
    val hasConflict: Boolean,
    val namesToLearn: List<String> = emptyList(),
)

/** Resolves the shared slot of the equipped item and forge candidate without fuzzy guessing. */
object ForgeComparisonResolver {
    fun resolve(
        equippedName: String,
        candidateName: String,
        build: BuildState,
        learnedNames: Map<String, SourceId> = emptyMap(),
    ): ForgeSlotResolution {
        val names = listOf(equippedName, candidateName)
        val detectedSlots = names.mapNotNull { name ->
            EquipmentSlotDetector.detect(name, learnedNames)
        }.distinct()
        val detected = detectedSlots.singleOrNull()
        val savedMatch = build.sources
            .filter { it.id in equipmentIds }
            .filter {
                EquipmentSlotDetector.normalizeName(it.name) ==
                    EquipmentSlotDetector.normalizeName(equippedName)
            }
            .singleOrNull()
            ?.id
        val sourceId = savedMatch ?: detected
        val hasConflict = detectedSlots.size > 1 ||
            sourceId != null && (
                detected?.let { it != sourceId } == true || names.any { name ->
                    EquipmentSlotDetector.conflictsWith(sourceId, name, learnedNames)
                }
            )
        return ForgeSlotResolution(
            sourceId = sourceId,
            hasConflict = hasConflict,
            namesToLearn = names.takeIf { sourceId != null && !hasConflict }.orEmpty(),
        )
    }

    private val equipmentIds = setOf(
        SourceId.HEAD,
        SourceId.TORSO,
        SourceId.GLOVE,
        SourceId.NECKLACE,
        SourceId.RING,
        SourceId.WEAPON,
        SourceId.BOOT,
        SourceId.BELT,
    )
}
