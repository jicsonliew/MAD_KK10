package my.edu.um.floodwatch.data.remote

import com.google.gson.annotations.SerializedName
import my.edu.um.floodwatch.BuildConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// === Google Gemini REST DTOs ===
data class GeminiGenerateRequest(
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig? = GeminiGenerationConfig()
)

data class GeminiContent(
    val role: String = "user",
    val parts: List<GeminiPart>
)

data class GeminiPart(
    val text: String? = null,
    @SerializedName("inline_data")
    val inlineData: GeminiInlineData? = null
)

data class GeminiInlineData(
    @SerializedName("mime_type")
    val mimeType: String,
    val data: String
)

data class GeminiGenerationConfig(
    val temperature: Double = 0.2,
    val maxOutputTokens: Int = 512
)

data class GeminiGenerateResponse(
    val candidates: List<GeminiCandidate>? = null
) {
    fun firstTextOrNull(): String? =
        candidates?.firstOrNull()?.content?.parts?.firstOrNull { !it.text.isNullOrBlank() }?.text
}

data class GeminiCandidate(
    val content: GeminiContent? = null
)

interface GeminiApiService {
    @POST("v1beta/models/gemini-2.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GeminiGenerateRequest
    ): GeminiGenerateResponse
}

// === Open-Meteo Live Weather API for Universiti Malaya (3.1209° N, 101.6538° E) ===
data class OpenMeteoResponse(
    val current: OpenMeteoCurrent? = null
)

data class OpenMeteoCurrent(
    val precipitation: Double? = null,
    val rain: Double? = null,
    @SerializedName("weather_code")
    val weatherCode: Int? = null
)

interface OpenMeteoApiService {
    @GET("v1/forecast")
    suspend fun getUmCampusWeather(
        @Query("latitude") latitude: Double = 3.1209,
        @Query("longitude") longitude: Double = 101.6538,
        @Query("current") currentFields: String = "precipitation,rain,weather_code",
        @Query("timezone") timezone: String = "Asia/Kuala_Lumpur"
    ): OpenMeteoResponse
}

// === UM FloodWatch REST Backend Auth & Sync Contract ===
data class BackendRegisterRequest(
    val email: String,
    val password: String,
    val displayName: String,
    val matricOrStaffId: String,
    val facultyOrCollege: String,
    val commuteMode: String
)

data class BackendLoginRequest(
    val email: String,
    val password: String
)

data class BackendChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String
)

data class BackendAuthResponse(
    val userId: String,
    val email: String,
    val displayName: String,
    val matricOrStaffId: String?,
    val facultyOrCollege: String?,
    val role: String,
    val accessToken: String,
    val refreshToken: String?,
    val commuteMode: String?,
    val subscribedZoneIds: List<String>?
)

data class BackendSyncOperationDto(
    val operationId: String,
    val operationType: String,
    val entityId: String,
    val actorUserId: String,
    val payloadJson: String,
    val createdAtEpochMs: Long
)

data class BackendSyncBatchRequest(
    val operations: List<BackendSyncOperationDto>
)

data class BackendSyncBatchResponse(
    val syncedOperationIds: List<String>,
    val serverTimestampMs: Long
)

data class BackendMessageResponse(
    val success: Boolean,
    val message: String
)

interface FloodBackendApiService {
    @POST("api/v1/auth/register")
    suspend fun registerAccount(@Body request: BackendRegisterRequest): BackendAuthResponse

    @POST("api/v1/auth/login")
    suspend fun loginAccount(@Body request: BackendLoginRequest): BackendAuthResponse

    @POST("api/v1/auth/change-password")
    suspend fun changePassword(@Body request: BackendChangePasswordRequest): BackendMessageResponse

    @POST("api/v1/auth/logout")
    suspend fun logoutAccount(): BackendMessageResponse

    @POST("api/v1/sync/batch")
    suspend fun syncBatch(@Body request: BackendSyncBatchRequest): BackendSyncBatchResponse
}

/**
 * OkHttp Interceptor injecting Bearer JWT credentials on authenticated UM FloodWatch backend calls.
 */
class AuthTokenInterceptor(
    private val tokenProvider: () -> String?
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenProvider()
        val requestBuilder = chain.request().newBuilder()
            .header("X-UM-Client", "UM-FloodWatch-Android/${BuildConfig.VERSION_NAME}")
        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }
        return chain.proceed(requestBuilder.build())
    }
}

object NetworkModule {
    private val baseOkHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    val geminiApi: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(baseOkHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GeminiApiService::class.java)
    }

    val weatherApi: OpenMeteoApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .client(baseOkHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OpenMeteoApiService::class.java)
    }

    fun createBackendApiOrNull(tokenProvider: () -> String?): FloodBackendApiService? {
        val configuredUrl = BuildConfig.BACKEND_BASE_URL.trim()
        if (configuredUrl.isBlank()) return null
        val normalizedBase = if (configuredUrl.endsWith("/")) configuredUrl else "$configuredUrl/"
        val authedClient = baseOkHttpClient.newBuilder()
            .addInterceptor(AuthTokenInterceptor(tokenProvider))
            .build()
        return runCatching {
            Retrofit.Builder()
                .baseUrl(normalizedBase)
                .client(authedClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(FloodBackendApiService::class.java)
        }.getOrNull()
    }
}
