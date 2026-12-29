package com.homemate.app.feature.auth.data

import com.homemate.app.core.auth.PendingJoin
import com.homemate.app.core.auth.Session
import com.homemate.app.core.auth.SessionStore
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.network.apiCall
import javax.inject.Inject

interface AuthRepository {
    suspend fun createFamily(request: CreateOrJoinRequest): ApiResult<Unit>
    suspend fun joinFamily(request: CreateOrJoinRequest): ApiResult<Unit>
    suspend fun resetPin(request: ResetPinRequest): ApiResult<Unit>

    /** Asks whether the admin has answered, and signs in if they accepted. */
    suspend fun checkJoin(): ApiResult<Unit>
}

class RemoteAuthRepository @Inject constructor(
    private val api: AuthApi,
    private val store: SessionStore,
) : AuthRepository {
    override suspend fun createFamily(request: CreateOrJoinRequest) =
        start { api.createFamily(request) }

    override suspend fun joinFamily(request: CreateOrJoinRequest): ApiResult<Unit> = apiCall {
        val response = api.joinFamily(request)
        val token = response.requestToken
        if (response.pending && token != null) {
            store.savePending(PendingJoin(token, response.family.name, code = response.code))
        } else {
            signIn(
                AuthResponse(
                    accessToken = checkNotNull(response.accessToken),
                    refreshToken = checkNotNull(response.refreshToken),
                    family = response.family,
                ),
            )
        }
    }

    override suspend fun checkJoin(): ApiResult<Unit> {
        val pending = store.pending.value?.takeIf { !it.declined } ?: return ApiResult.Success(Unit)
        val result = apiCall {
            val answer = api.joinStatus(JoinStatusRequest(pending.requestToken))
            // Cancelled or replaced while we waited: the answer no longer counts.
            if (store.pending.value?.requestToken != pending.requestToken) return@apiCall
            when (answer.status) {
                "accepted" -> answer.session?.let(::signIn)
                "declined" -> store.savePending(pending.copy(declined = true))
            }
            Unit
        }
        // The request ran out or was already used: they can join again.
        if (result is ApiResult.Rejected && result.code == "SESSION_EXPIRED") {
            store.savePending(null)
        }
        return result
    }

    override suspend fun resetPin(request: ResetPinRequest) =
        start { api.resetPin(request) }

    private suspend fun start(request: suspend () -> AuthResponse): ApiResult<Unit> =
        apiCall { signIn(request()) }

    private fun signIn(response: AuthResponse) {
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
