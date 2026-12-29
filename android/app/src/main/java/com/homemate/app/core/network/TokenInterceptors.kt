package com.homemate.app.core.network

import com.homemate.app.core.auth.SessionStore
import com.homemate.app.feature.auth.data.AuthApi
import com.homemate.app.feature.auth.data.RefreshRequest
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val AUTHORIZATION = "Authorization"

class AccessTokenInterceptor @Inject constructor(
    private val store: SessionStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = store.session.value?.accessToken
        val request = if (token == null) {
            chain.request()
        } else {
            chain.request().newBuilder().header(AUTHORIZATION, "Bearer $token").build()
        }
        return chain.proceed(request)
    }
}

/** On a 401, swaps the refresh token once and repeats the request. */
@Singleton
class TokenRefresher @Inject constructor(
    private val store: SessionStore,
    private val api: AuthApi,
) : Authenticator {
    @Synchronized
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) return null
        val session = store.session.value ?: return null
        val sent = response.request.header(AUTHORIZATION) ?: return null

        // Another request may have refreshed while this one waited.
        val accessToken = if (sent != "Bearer ${session.accessToken}") {
            session.accessToken
        } else {
            val result = try {
                api.refresh(RefreshRequest(session.refreshToken)).execute()
            } catch (_: IOException) {
                return null // offline: stay signed in
            }
            val tokens = result.body()
            if (tokens == null) {
                if (result.code() == 401) store.clear()
                return null
            }
            store.save(
                session.copy(
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                ),
            )
            tokens.accessToken
        }
        return response.request.newBuilder()
            .header(AUTHORIZATION, "Bearer $accessToken")
            .build()
    }
}
