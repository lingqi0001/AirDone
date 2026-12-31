package com.todo.app

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Small write-ahead journal for the multi-store import transaction.
 *
 * Android cannot put SharedPreferences and SQLite in one transaction, so the importer writes a
 * complete snapshot of the previous state first. If the process dies before COMMITTED, the next
 * process start restores that snapshot before any list is read or any alarm is scheduled.
 */
internal class RecoveryJournal(private val directory: File) {

    enum class Phase { READY, APPLYING, COMMITTED, ROLLED_BACK, FAILED }

    data class Snapshot(val backupJson: String, val mergeJson: String)

    private val journalFile = File(directory, "journal.json")
    private val snapshotFile = File(directory, "snapshot.json")
    private val mergeFile = File(directory, "merge.json")

    fun phase(): Phase? {
        if (!journalFile.isFile) return null
        return runCatching {
            Phase.valueOf(JSONObject(journalFile.readText()).optString("phase"))
        }.getOrNull()
    }

    fun prepare(snapshot: Snapshot) {
        directory.mkdirs()
        writeAtomic(snapshotFile, snapshot.backupJson.toByteArray(Charsets.UTF_8))
        writeAtomic(mergeFile, snapshot.mergeJson.toByteArray(Charsets.UTF_8))
        writePhase(Phase.READY)
    }

    fun markApplying() = writePhase(Phase.APPLYING)

    fun markCommitted() = writePhase(Phase.COMMITTED)

    fun markRolledBack() = writePhase(Phase.ROLLED_BACK)

    fun markFailed() = writePhase(Phase.FAILED)

    fun readSnapshot(): Snapshot? {
        if (!snapshotFile.isFile) return null
        return runCatching {
            Snapshot(
                backupJson = snapshotFile.readText(),
                mergeJson = if (mergeFile.isFile) mergeFile.readText() else EMPTY_MERGE,
            )
        }.getOrNull()
    }

    fun cleanup() {
        snapshotFile.delete()
        mergeFile.delete()
        journalFile.delete()
    }

    private fun writePhase(phase: Phase) {
        val payload = JSONObject()
            .put("version", 1)
            .put("phase", phase.name)
            .put("updatedAt", System.currentTimeMillis())
            .toString()
        writeAtomic(journalFile, payload.toByteArray(Charsets.UTF_8))
    }

    private fun writeAtomic(target: File, bytes: ByteArray) {
        directory.mkdirs()
        val temp = File(directory, "${target.name}.tmp")
        FileOutputStream(temp).use { stream ->
            stream.write(bytes)
            stream.flush()
            stream.fd.sync()
        }
        runCatching {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }.getOrElse {
            // ATOMIC_MOVE is unavailable on a few file systems; fall back to a replace move.
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        const val DIRECTORY_NAME = "backup_restore"
        const val EMPTY_MERGE = "{\"version\":1,\"entries\":[]}"
    }
}
