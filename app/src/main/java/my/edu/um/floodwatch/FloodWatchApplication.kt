package my.edu.um.floodwatch

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import my.edu.um.floodwatch.ai.FloodAiEngine
import my.edu.um.floodwatch.data.auth.SessionTokenManager
import my.edu.um.floodwatch.data.local.FloodWatchDatabase
import my.edu.um.floodwatch.data.remote.ConnectivityObserver
import my.edu.um.floodwatch.data.remote.FirebaseDataSource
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
        val firebaseDataSource = runCatching {
            val app = FirebaseApp.initializeApp(this) ?: FirebaseApp.getInstance()
            FirebaseDataSource(
                auth = FirebaseAuth.getInstance(app),
                firestore = FirebaseFirestore.getInstance(app)
            )
        }.getOrNull()
        val authRepository = AuthRepository(
            userAccountDao = database.userAccountDao(),
            userProfileDao = database.userProfileDao(),
            sessionTokenManager = sessionTokenManager,
            connectivityObserver = connectivityObserver,
            firebase = firebaseDataSource
        )
        val aiEngine = FloodAiEngine(
            appContext = this,
            geminiApi = NetworkModule.geminiApi
        )
        val notificationHelper = FloodNotificationHelper(this)

        repository = FloodWatchRepository(
            database = database,
            weatherApi = NetworkModule.weatherApi,
            firebaseDataSource = firebaseDataSource,
            authRepository = authRepository,
            connectivityObserver = connectivityObserver,
            aiEngine = aiEngine,
            notificationHelper = notificationHelper
        )
    }
}
