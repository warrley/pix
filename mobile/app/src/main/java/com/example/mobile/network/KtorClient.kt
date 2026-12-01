package com.example.mobile.network

import com.example.mobile.BuildConfig
import com.example.mobile.model.ApiResponse
import com.example.mobile.model.TokenResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.DEFAULT
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

object KtorClient {
    private const val TIMEOUT_MILLIS = 10_000L
    private const val LOGIN_PATH = "auth/token"
    private const val REFRESH_PATH = "auth/refresh"

    fun create(
        sessionStore: SessionStore,
        engine: HttpClientEngine = Android.create(),
        baseUrl: String = BuildConfig.API_BASE_URL
    ): HttpClient {
        val refreshMutex = Mutex()
        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

        val client = HttpClient(engine) {
            install(ContentNegotiation) {
                json(Json {
                    isLenient = true
                    ignoreUnknownKeys = true
                    encodeDefaults = true
                })
            }

            install(HttpTimeout) {
                requestTimeoutMillis = TIMEOUT_MILLIS
                connectTimeoutMillis = TIMEOUT_MILLIS
                socketTimeoutMillis = TIMEOUT_MILLIS
            }

            if (BuildConfig.DEBUG) {
                install(Logging) {
                    logger = Logger.DEFAULT
                    level = LogLevel.INFO
                    sanitizeHeader { header -> header.equals(HttpHeaders.Authorization, ignoreCase = true) }
                }
            }

            defaultRequest {
                url(normalizedBase)
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                sessionStore.token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
            }
        }

        // Proactively rotate tokens nearing expiration and end session on 401.
        client.plugin(HttpSend).intercept { request ->
            val path = request.url.encodedPath
            val isLogin = path.endsWith(LOGIN_PATH)
            val isRefresh = path.endsWith(REFRESH_PATH)

            if (!isLogin && !isRefresh && sessionStore.token != null && sessionStore.isExpiringSoon()) {
                refreshMutex.withLock {
                    val currentToken = sessionStore.token
                    if (currentToken != null && sessionStore.isExpiringSoon()) {
                        runCatching {
                            val refreshReq = HttpRequestBuilder().apply {
                                method = HttpMethod.Post
                                url.takeFrom(normalizedBase + REFRESH_PATH)
                                header(HttpHeaders.Authorization, "Bearer $currentToken")
                                header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                            }
                            val refreshCall = execute(refreshReq)
                            if (refreshCall.response.status == HttpStatusCode.OK) {
                                val fresh = refreshCall.response.body<ApiResponse<TokenResponse>>().data
                                if (fresh != null) {
                                    sessionStore.start(
                                        Session(
                                            token = fresh.accessToken,
                                            user = fresh.user,
                                            expiresAtMillis = SessionStore.parseIso8601Millis(fresh.expiresAt)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                sessionStore.token?.let { freshToken ->
                    request.headers.remove(HttpHeaders.Authorization)
                    request.header(HttpHeaders.Authorization, "Bearer $freshToken")
                }
            }

            val call = execute(request)
            if (call.response.status == HttpStatusCode.Unauthorized && !isLogin && !isRefresh && sessionStore.token != null) {
                sessionStore.end(expired = true)
            }
            call
        }
        return client
    }
}
