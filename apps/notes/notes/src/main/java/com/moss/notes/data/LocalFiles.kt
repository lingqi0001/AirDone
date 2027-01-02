package com.moss.notes.data

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** Publish a complete JSON document without truncating the previous version on write failure. */
internal fun File.replaceTextAtomically(text: String) {
    val temp = File.createTempFile(name, ".tmp", parentFile)
    try {
        temp.writeText(text)
        Files.move(temp.toPath(), toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    } finally {
        temp.delete()
    }
}
