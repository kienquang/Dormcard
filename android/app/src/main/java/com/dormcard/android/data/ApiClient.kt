package com.dormcard.android.data

import com.google.gson.Gson
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiClient(
    private val tokenStore: TokenStore,
    private val onSessionExpired: () -> Unit = {}
) {
    private val gson = Gson()
    @Volatile
    private var cachedBaseUrl: String? = null
    @Volatile
    private var cachedService: DormApiService? = null

    fun service(): DormApiService {
        val currentUrl = tokenStore.baseUrl
        val existing = cachedService
        if (existing != null && cachedBaseUrl == currentUrl) {
            return existing
        }
        synchronized(this) {
            val recheck = cachedService
            if (recheck != null && cachedBaseUrl == currentUrl) {
                return recheck
            }
            val authRetrofit = Retrofit.Builder()
                .baseUrl(currentUrl)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(DormApiService::class.java)

            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }

            val authInterceptor = Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val isAuthPath = path.endsWith("/auth/login") || path.endsWith("/auth/refresh")
                val token = tokenStore.accessToken
                val nextReq = if (!isAuthPath && !token.isNullOrBlank()) {
                    req.newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build()
                } else {
                    req
                }
                chain.proceed(nextReq)
            }

            val tokenAuthenticator = object : Authenticator {
                override fun authenticate(route: Route?, response: Response): Request? {
                    if (responseCount(response) >= 2) return null
                    val refresh = tokenStore.refreshToken ?: return null
                    val refreshed = runCatching {
                        authRetrofit.refreshSync(RefreshRequest(refresh)).execute()
                    }.getOrNull()

                    if (refreshed != null && refreshed.isSuccessful) {
                        val body = refreshed.body() ?: return null
                        tokenStore.saveSession(body)
                        return response.request.newBuilder()
                            .header("Authorization", "Bearer ${body.accessToken}")
                            .build()
                    }
                    tokenStore.clearSession()
                    onSessionExpired()
                    return null
                }

                private fun responseCount(response: Response): Int {
                    var count = 1
                    var prior = response.priorResponse
                    while (prior != null) {
                        count++
                        prior = prior.priorResponse
                    }
                    return count
                }
            }

            val okHttp = OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .addInterceptor(authInterceptor)
                .addInterceptor(logging)
                .authenticator(tokenAuthenticator)
                .build()

            val created = Retrofit.Builder()
                .baseUrl(currentUrl)
                .client(okHttp)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(DormApiService::class.java)

            cachedBaseUrl = currentUrl
            cachedService = created
            return created
        }
    }

    fun extractErrorMessage(throwable: Throwable): String {
        return when (throwable) {
            is HttpException -> {
                val raw = throwable.response()?.errorBody()?.string()
                val parsed = runCatching {
                    gson.fromJson(raw, ApiErrorResponse::class.java)
                }.getOrNull()
                parsed?.message ?: "Lỗi máy chủ (HTTP ${throwable.code()})"
            }
            is IOException -> {
                "Không thể kết nối tới máy chủ. Vui lòng kiểm tra kết nối mạng."
            }
            else -> throwable.message ?: "Đã xảy ra lỗi không xác định"
        }
    }
}
