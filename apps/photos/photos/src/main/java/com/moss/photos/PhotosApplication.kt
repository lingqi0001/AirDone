package com.moss.photos

import android.app.Application
import com.moss.photos.data.PhotosRepository

class PhotosApplication : Application() {
    val repository: PhotosRepository by lazy { PhotosRepository(this) }

    override fun onCreate() {
        super.onCreate()
    }
}
