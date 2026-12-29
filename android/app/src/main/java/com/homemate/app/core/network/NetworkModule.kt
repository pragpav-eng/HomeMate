package com.homemate.app.core.network

import com.homemate.app.BuildConfig
import com.homemate.app.feature.auth.data.AuthApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true }

    /** Sign-in calls use a plain client, so refreshing can never loop. */
    @Provides
    @Singleton
    fun authApi(json: Json): AuthApi =
        retrofit(client().build(), json).create(AuthApi::class.java)

    /** For every signed-in feature. */
    @Provides
    @Singleton
    fun signedInRetrofit(
        json: Json,
        accessToken: AccessTokenInterceptor,
        refresher: TokenRefresher,
    ): Retrofit = retrofit(
        client().addInterceptor(accessToken).authenticator(refresher).build(),
        json,
    )

    // Long, because a free server takes about a minute to wake up.
    private fun client() = OkHttpClient.Builder()
        .callTimeout(90, TimeUnit.SECONDS)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)

    private fun retrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}
