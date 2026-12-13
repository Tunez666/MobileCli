package com.tunez.lifetree.data.api

import com.tunez.lifetree.data.local.TokenStorage
import com.tunez.lifetree.data.sync.SyncApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    private const val BASE_URL =
        "https://lifetreets.onrender.com/"

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val loggingInterceptor =
        HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.NONE
        }

    private fun createAuthInterceptor(
        tokenStorage: TokenStorage
    ) = Interceptor { chain ->

        if (chain.request().header("Authorization") != null) return@Interceptor chain.proceed(chain.request())

        val token = runBlocking {
            tokenStorage.accessToken.first()
        }

        val request = chain.request()
            .newBuilder()
            .apply {
                if (!token.isNullOrBlank()) {
                    addHeader(
                        "Authorization",
                        "Bearer $token"
                    )
                }
            }
            .build()

        chain.proceed(request)
    }

    private fun createRetrofit(tokenStorage: TokenStorage): Retrofit {
        val okHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .callTimeout(90, TimeUnit.SECONDS)
                .addInterceptor(
                    createAuthInterceptor(tokenStorage)
                )
                .addInterceptor(loggingInterceptor)
                .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(
                json.asConverterFactory(
                    "application/json".toMediaType()
                )
            )
            .build()
    }

    internal fun createSyncApi(tokenStorage: TokenStorage): SyncApi =
        createRetrofit(tokenStorage).create(SyncApi::class.java)

    fun createWorkspaceApi(tokenStorage: TokenStorage): WorkspaceApi =
        createRetrofit(tokenStorage).create(WorkspaceApi::class.java)

    fun createAuthApi(tokenStorage: TokenStorage): AuthApi =
        createRetrofit(tokenStorage).create(AuthApi::class.java)

    fun createUsersApi(tokenStorage: TokenStorage): UsersApi =
        createRetrofit(tokenStorage).create(UsersApi::class.java)

    fun createNotesApi(tokenStorage: TokenStorage): NotesApi =
        createRetrofit(tokenStorage).create(NotesApi::class.java)

    fun createTaskApi(tokenStorage: TokenStorage): TaskApi =
        createRetrofit(tokenStorage).create(TaskApi::class.java)
}