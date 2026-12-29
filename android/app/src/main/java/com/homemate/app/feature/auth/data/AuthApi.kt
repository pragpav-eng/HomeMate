package com.homemate.app.feature.auth.data

import kotlinx.serialization.Serializable
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/** Who is signing in: a family, and a person in it. */
@Serializable
data class CreateOrJoinRequest(
    val familyName: String,
    val relation: String,
    val name: String,
    val pin: String,
)

@Serializable
data class ResetPinRequest(
    val familyName: String,
    val relation: String,
    val name: String,
    val recoveryCode: String,
    val newPin: String,
)

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class FamilyDto(val name: String)

@Serializable
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val family: FamilyDto,
    val recoveryCode: String? = null,
)

/** Either signed in, or waiting for an admin with a [requestToken]. */
@Serializable
data class JoinResponse(
    val family: FamilyDto,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val pending: Boolean = false,
    val requestToken: String? = null,
    /** The admin sees the same one, to know which phone they accept. */
    val code: String = "",
)

@Serializable
data class JoinStatusRequest(val requestToken: String)

@Serializable
data class JoinStatusResponse(
    /** "pending", "accepted" or "declined". */
    val status: String,
    val session: AuthResponse? = null,
)

@Serializable
data class TokenResponse(val accessToken: String, val refreshToken: String)

interface AuthApi {
    @POST("families")
    suspend fun createFamily(@Body body: CreateOrJoinRequest): AuthResponse

    @POST("families/join")
    suspend fun joinFamily(@Body body: CreateOrJoinRequest): JoinResponse

    @POST("families/join/status")
    suspend fun joinStatus(@Body body: JoinStatusRequest): JoinStatusResponse

    @POST("families/reset-pin")
    suspend fun resetPin(@Body body: ResetPinRequest): AuthResponse

    @POST("auth/logout")
    suspend fun logOut(@Body body: RefreshRequest): Response<Unit>

    /** Blocking, for use inside the OkHttp authenticator. */
    @POST("auth/refresh")
    fun refresh(@Body body: RefreshRequest): Call<TokenResponse>
}
