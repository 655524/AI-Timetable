package com.sakana.timetable

import android.app.Application
import com.sakana.timetable.ai.MultimodalImportEngine
import com.sakana.timetable.data.local.TimetableDatabase
import com.sakana.timetable.data.prefs.AppPreferences
import com.sakana.timetable.data.repository.TimetableRepository
import com.sakana.timetable.server.AiNotificationHelper
import com.sakana.timetable.server.AiServerManager
import com.sakana.timetable.sync.CloudSyncEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class TimetableApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var sharedHttpClient: OkHttpClient
        private set
    lateinit var database: TimetableDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var repository: TimetableRepository
        private set
    lateinit var serverManager: AiServerManager
        private set
    lateinit var importEngine: MultimodalImportEngine
        private set
    lateinit var cloudSyncEngine: CloudSyncEngine
        private set

    override fun onCreate() {
        super.onCreate()
        AiNotificationHelper.ensureChannels(this)
        sharedHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
        database = TimetableDatabase.getInstance(this)
        preferences = AppPreferences(this)
        repository = TimetableRepository(this, database, preferences)
        serverManager = AiServerManager(this, repository)
        importEngine = MultimodalImportEngine(this, sharedHttpClient)
        cloudSyncEngine = CloudSyncEngine(repository, preferences, sharedHttpClient)

        appScope.launch {
            repository.ensureInitialized()
            val prefs = preferences.getSnapshot()
            if (prefs.serverAutoStart) {
                serverManager.requestStart(prefs.serverPort)
            }
        }
    }
}
