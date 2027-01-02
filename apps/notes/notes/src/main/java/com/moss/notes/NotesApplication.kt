package com.moss.notes

import android.app.Application
import com.moss.notes.data.NotesRepository
import com.moss.notes.sync.NotesEngine

class NotesApplication : Application() {
    // Keep one writer and sync observer across Activity recreation.
    val repository by lazy { NotesRepository(this).also { it.initialize() } }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            NotesEngine.lockNotes()
        }
    }
}
