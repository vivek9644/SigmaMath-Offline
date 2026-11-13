package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.UserPreferencesManager
import com.example.data.repository.MathRepository
import com.example.tts.AudioTutorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SigmaMathApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var repository: MathRepository
        private set
    lateinit var preferencesManager: UserPreferencesManager
        private set
    lateinit var audioTutor: AudioTutorManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getDatabase(this)
        repository = MathRepository(database.problemDao(), database.formulaDao())
        preferencesManager = UserPreferencesManager(this)
        audioTutor = AudioTutorManager(this)

        CoroutineScope(Dispatchers.IO).launch {
            repository.checkAndSeedFormulas()
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        audioTutor.shutdown()
    }
}
