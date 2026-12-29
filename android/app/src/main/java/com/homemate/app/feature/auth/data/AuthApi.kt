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

@Serializable
data class TokenResponse(val accessToken: String, val refreshToken: String)

interface AuthApi {
    @POST("families")
    suspend fun createFamily(@Body body: CreateOrJoinRequest): AuthResponse

    @POST("families/join")
    suspend fun joinFamily(@Body body: CreateOrJoinRequest): AuthResponse

    @POST("families/reset-pin")
    suspend fun resetPin(@Body body: ResetPinRequest): AuthResponse

    @POST("auth/logout")
    suspend fun logOut(@Body body: RefreshRequest): Response<Unit>

    /** Blocking, for use inside the OkHttp authenticator. */
    @POST("auth/refresh")
    fun refresh(@Body body: RefreshRequest): Call<TokenResponse>
}
