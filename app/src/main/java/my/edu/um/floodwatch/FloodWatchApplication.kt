package my.edu.um.floodwatch

import android.app.Application
import my.edu.um.floodwatch.ai.FloodAiEngine
import my.edu.um.floodwatch.data.auth.SessionTokenManager
import my.edu.um.floodwatch.data.local.FloodWatchDatabase
import my.edu.um.floodwatch.data.remote.ConnectivityObserver
import my.edu.um.floodwatch.data.remote.NetworkModule
import my.edu.um.floodwatch.data.repository.AuthRepository
import my.edu.um.floodwatch.data.repository.FloodNotificationHelper
import my.edu.um.floodwatch.data.repository.FloodWatchRepository

class FloodWatchApplication : Application() {

    lateinit var repository: FloodWatchRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = FloodWatchDatabase.getInstance(this)
        val connectivityObserver = ConnectivityObserver(this)
        val sessionTokenManager = SessionTokenManager(this)
        val remoteBackendApi = NetworkModule.createBackendApiOrNull {
            sessionTokenManager.currentValidBearerToken()
        }
        val authRepository = AuthRepository(
            userAccountDao = database.userAccountDao(),
            userProfileDao = database.userProfileDao(),
            pendingSyncDao = database.pendingSyncDao(),
            sessionTokenManager = sessionTokenManager,
            connectivityObserver = connectivityObserver,
            remoteBackendApi = remoteBackendApi
        )
        val aiEngine = FloodAiEngine(
            appContext = this,
            geminiApi = NetworkModule.geminiApi
        )
        val notificationHelper = FloodNotificationHelper(this)

        repository = FloodWatchRepository(
            database = database,
            weatherApi = NetworkModule.weatherApi,
            remoteBackendApi = remoteBackendApi,
            authRepository = authRepository,
            connectivityObserver = connectivityObserver,
            aiEngine = aiEngine,
            notificationHelper = notificationHelper
        )
    }
}
