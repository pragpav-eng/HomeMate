package com.homemate.app.feature.auth.data

import com.homemate.app.core.auth.Session
import com.homemate.app.core.auth.SessionStore
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.network.apiCall
import javax.inject.Inject

interface AuthRepository {
    suspend fun createFamily(request: CreateOrJoinRequest): ApiResult<Unit>
    suspend fun joinFamily(request: CreateOrJoinRequest): ApiResult<Unit>
    suspend fun resetPin(request: ResetPinRequest): ApiResult<Unit>
}

class RemoteAuthRepository @Inject constructor(
    private val api: AuthApi,
    private val store: SessionStore,
) : AuthRepository {
    override suspend fun createFamily(request: CreateOrJoinRequest) =
        start { api.createFamily(request) }

    override suspend fun joinFamily(request: CreateOrJoinRequest) =
        start { api.joinFamily(request) }

    override suspend fun resetPin(request: ResetPinRequest) =
        start { api.resetPin(request) }

    private suspend fun start(request: suspend () -> AuthResponse): ApiResult<Unit> = apiCall {
        val response = request()
        store.save(
            Session(
                accessToken = response.accessToken,
                refreshToken = response.refreshToken,
                familyName = response.family.name,
                recoveryCode = response.recoveryCode,
            ),
        )
    }
}
