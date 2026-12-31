package com.todo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecoveryJournalTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun phasesSurviveAndSnapshotRoundTrips() {
        val directory = temporaryFolder.newFolder("recovery")
        val journal = RecoveryJournal(directory)
        journal.prepare(
            RecoveryJournal.Snapshot(
                backupJson = "{\"snapshot\":true}",
                mergeJson = "{\"entries\":[]}",
            ),
        )
        assertEquals(RecoveryJournal.Phase.READY, journal.phase())

        journal.markApplying()
        assertEquals(RecoveryJournal.Phase.APPLYING, journal.phase())

        val snapshot = journal.readSnapshot()
        assertNotNull(snapshot)
        assertEquals("{\"snapshot\":true}", snapshot!!.backupJson)
        assertEquals("{\"entries\":[]}", snapshot.mergeJson)

        journal.markCommitted()
        assertEquals(RecoveryJournal.Phase.COMMITTED, journal.phase())

        journal.cleanup()
        assertFalse(journal.phase() != null)
        assertFalse(directory.resolve("snapshot.json").exists())
        assertFalse(directory.resolve("journal.json").exists())
    }

    @Test
    fun failedPhaseIsKeptForDiagnosis() {
        val journal = RecoveryJournal(temporaryFolder.newFolder("failed"))
        journal.prepare(RecoveryJournal.Snapshot("{}", "{\"entries\":[]}"))
        journal.markFailed()
        assertEquals(RecoveryJournal.Phase.FAILED, journal.phase())
        assertTrue(journal.readSnapshot() != null)
        journal.cleanup()
    }
}
