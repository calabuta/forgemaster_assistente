package com.joaodegrandi.forgemasterassistente.storage

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.joaodegrandi.forgemasterassistente.model.BuildState
import com.joaodegrandi.forgemasterassistente.model.CropProfile
import com.joaodegrandi.forgemasterassistente.model.DefaultCropProfiles
import com.joaodegrandi.forgemasterassistente.model.NormalizedRect
import com.joaodegrandi.forgemasterassistente.model.NumericField
import com.joaodegrandi.forgemasterassistente.model.PanelType
import com.joaodegrandi.forgemasterassistente.model.SourceId
import com.joaodegrandi.forgemasterassistente.model.SourceRecord
import com.joaodegrandi.forgemasterassistente.model.WeaponMode
import java.io.File
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppStorageTest {
    private lateinit var storage: AppStorage
    private lateinit var scope: CoroutineScope
    private lateinit var dataFile: File

    @Before
    fun setUpIsolatedDataStore() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val targetContext = instrumentation.targetContext
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStoreDirectory = File(targetContext.cacheDir, "datastore-tests").apply {
            check(mkdirs() || isDirectory) { "Não foi possível criar o diretório temporário" }
        }
        dataFile = File(
            dataStoreDirectory,
            "forgemaster-test-${System.nanoTime()}.preferences_pb",
        )
        assertFalse(dataFile.absolutePath.contains("forgemaster_state.preferences_pb"))
        storage = AppStorage(
            PreferenceDataStoreFactory.create(scope = scope) { dataFile },
        )
    }

    @After
    fun tearDownIsolatedDataStore() {
        if (::scope.isInitialized) scope.cancel()
        if (::dataFile.isInitialized) dataFile.delete()
    }

    @Test
    fun defaultsAreSafeAndModeRestoresFromSerializedState() = runBlocking {
        assertEquals(WeaponMode.MELEE, storage.weaponModeFlow.first())
        assertTrue(storage.buildFlow.first().sources.isEmpty())
        assertNull(storage.undoFlow.first())
        assertEquals(DefaultCropProfiles.profiles, storage.cropProfilesFlow.first())

        storage.saveWeaponMode(WeaponMode.RANGED)

        assertEquals(WeaponMode.RANGED, storage.weaponModeFlow.first())
        assertEquals(WeaponMode.RANGED, storage.currentMode())
    }

    @Test
    fun calibrationProgressContinuesAtNextSourceAndCanBeDiscarded() = runBlocking {
        val selected = listOf(SourceId.HEAD, SourceId.GLOVE)

        storage.saveCalibrationSource(head("250"), selected)
        val afterHead = storage.calibrationFlow.first()
        assertEquals(SourceId.GLOVE, afterHead.currentSource)
        assertEquals("250", afterHead.build.source(SourceId.HEAD)?.baseHealth?.value)

        storage.saveCalibrationSource(glove("100", "Grip of Torment"), selected)
        val completeDraft = storage.calibrationFlow.first()
        assertNull(completeDraft.currentSource)
        assertEquals(2, completeDraft.build.sources.size)

        storage.discardCalibration()
        assertTrue(storage.calibrationFlow.first().build.sources.isEmpty())
    }

    @Test
    fun saveBuildLearnsEveryEquipmentNameButNotPetsOrMounts() = runBlocking {
        val build = BuildState(
            listOf(
                head("250", "Spite Crown"),
                glove("100", "Grip of Torment"),
                weapon("300", "Black Hammer"),
                pet(SourceId.PET_1, "50", "Kitsune"),
                mount("220", "Pig"),
            ),
        )

        storage.saveBuild(build)

        val learned = storage.learnedEquipmentNamesFlow.first()
        assertEquals(SourceId.HEAD, learned["spite crown"])
        assertEquals(SourceId.GLOVE, learned["grip of torment"])
        assertEquals(SourceId.WEAPON, learned["black hammer"])
        assertFalse("kitsune" in learned)
        assertFalse("pig" in learned)
    }

    @Test
    fun calibrationAndReplacementLearnNamesWithoutOverwritingConflict() = runBlocking {
        storage.saveCalibrationSource(
            glove("100", "Phase Shift"),
            listOf(SourceId.GLOVE),
        )
        storage.saveBuild(BuildState(listOf(glove("100", "Grip of Torment"))))

        assertTrue(
            storage.confirmReplacement(
                SourceId.GLOVE,
                glove("120", "Gravity Gloves"),
            ),
        )
        storage.learnEquipmentNames(listOf("Phase Shift"), SourceId.RING)

        val learned = storage.learnedEquipmentNamesFlow.first()
        assertEquals(SourceId.GLOVE, learned["phase shift"])
        assertEquals(SourceId.GLOVE, learned["grip of torment"])
        assertEquals(SourceId.GLOVE, learned["gravity gloves"])
    }

    @Test
    fun replacementKeepsManualModeAndUndoRestoresExactSourceOnce() = runBlocking {
        val original = weapon("300", "Black Hammer").copy(rarity = "Quantum", level = 109)
        val candidate = weapon("372", "Black Sword & Shield").copy(
            rarity = "Quantum",
            level = 101,
        )
        storage.saveBuild(BuildState(listOf(original)))
        storage.saveWeaponMode(WeaponMode.RANGED)

        assertTrue(storage.confirmReplacement(SourceId.WEAPON, candidate))
        assertEquals(candidate, storage.buildFlow.first().source(SourceId.WEAPON))
        assertEquals(WeaponMode.RANGED, storage.weaponModeFlow.first())
        assertNotNull(storage.undoFlow.first())

        assertTrue(storage.undoLastReplacement())
        assertEquals(original, storage.buildFlow.first().source(SourceId.WEAPON))
        assertEquals(WeaponMode.RANGED, storage.weaponModeFlow.first())
        assertNull(storage.undoFlow.first())
        assertFalse(storage.undoLastReplacement())
    }

    @Test
    fun secondReplacementKeepsOnlyImmediatelyPreviousSourceForUndo() = runBlocking {
        storage.saveBuild(BuildState(listOf(glove("100", "A"))))
        storage.confirmReplacement(SourceId.GLOVE, glove("120", "B"))
        storage.confirmReplacement(SourceId.GLOVE, glove("140", "C"))

        assertTrue(storage.undoLastReplacement())
        assertEquals("B", storage.buildFlow.first().source(SourceId.GLOVE)?.name)
        assertFalse(storage.undoLastReplacement())
    }

    @Test
    fun petReplacementIsAtomicAndChangesOnlySelectedSlot() = runBlocking {
        val pet1 = pet(SourceId.PET_1, "100", "Kitsune A")
        val pet2 = pet(SourceId.PET_2, "200", "Serpent")
        val pet3 = pet(SourceId.PET_3, "300", "Kitsune B")
        storage.saveBuild(BuildState(listOf(pet1, pet2, pet3)))
        val candidateWithDraftId = pet(SourceId.PET_1, "250", "Cerberus")

        assertTrue(storage.confirmReplacement(SourceId.PET_2, candidateWithDraftId))

        val persisted = storage.buildFlow.first()
        assertEquals(3, persisted.sources.size)
        assertEquals(pet1, persisted.source(SourceId.PET_1))
        assertEquals(pet3, persisted.source(SourceId.PET_3))
        assertEquals("Cerberus", persisted.source(SourceId.PET_2)?.name)
        assertEquals(SourceId.PET_2, persisted.source(SourceId.PET_2)?.id)
        assertTrue(listOf(SourceId.PET_1, SourceId.PET_2, SourceId.PET_3).all {
            persisted.source(it) != null
        })
    }

    @Test
    fun failedReplacementChangesNeitherBuildNorUndo() = runBlocking {
        val build = BuildState(listOf(head("250", "Spite Crown")))
        storage.saveBuild(build)

        assertFalse(storage.confirmReplacement(SourceId.GLOVE, glove("100", "Grip")))
        assertEquals(build, storage.buildFlow.first())
        assertNull(storage.undoFlow.first())
    }

    @Test
    fun cropProfilesPersistAndResetWithoutChangingBuildOrMode() = runBlocking {
        val build = BuildState(listOf(head("250", "Spite Crown")))
        storage.saveBuild(build)
        storage.saveWeaponMode(WeaponMode.RANGED)
        val custom = listOf(
            CropProfile(PanelType.PET_DETAIL, NormalizedRect(0.1f, 0.2f, 0.8f, 0.9f)),
        )

        storage.saveCropProfiles(custom)
        assertEquals(custom, storage.cropProfilesFlow.first())
        storage.resetCropProfiles()

        assertEquals(DefaultCropProfiles.profiles, storage.cropProfilesFlow.first())
        assertEquals(build, storage.buildFlow.first())
        assertEquals(WeaponMode.RANGED, storage.weaponModeFlow.first())
    }

    private fun glove(damage: String, name: String = "") = SourceRecord(
        id = SourceId.GLOVE,
        name = name,
        baseDamage = NumericField.recognized(BigDecimal(damage)),
        baseHealth = NumericField.expectedAbsent(),
        ocrConfidence = 1f,
    )

    private fun head(health: String, name: String = "") = SourceRecord(
        id = SourceId.HEAD,
        name = name,
        baseDamage = NumericField.expectedAbsent(),
        baseHealth = NumericField.recognized(BigDecimal(health)),
        ocrConfidence = 1f,
    )

    private fun weapon(damage: String, name: String) = SourceRecord(
        id = SourceId.WEAPON,
        name = name,
        baseDamage = NumericField.recognized(BigDecimal(damage)),
        baseHealth = NumericField.expectedAbsent(),
        ocrConfidence = 1f,
    )

    private fun pet(id: SourceId, damage: String, name: String) = SourceRecord(
        id = id,
        name = name,
        level = 1,
        baseDamage = NumericField.recognized(BigDecimal(damage)),
        baseHealth = NumericField.recognized(BigDecimal("1")),
        ocrConfidence = 1f,
    )

    private fun mount(damage: String, name: String) = SourceRecord(
        id = SourceId.MOUNT,
        name = name,
        level = 1,
        baseDamage = NumericField.recognized(BigDecimal(damage)),
        baseHealth = NumericField.recognized(BigDecimal("1")),
        ocrConfidence = 1f,
    )
}
