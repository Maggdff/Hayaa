package com.inspector.pro

import android.app.Application
import androidx.room.Room
import com.inspector.pro.data.AppDb
import com.inspector.pro.data.CaptureRepository

class InspectorApp : Application() {
    lateinit var repo: CaptureRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val db = Room.databaseBuilder(this, AppDb::class.java, "inspector.db").build()
        repo = CaptureRepository(this, db.dao())
    }
}
