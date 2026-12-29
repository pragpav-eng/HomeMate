package com.homemate.app.feature.family.data

import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.network.apiCall
import com.homemate.app.core.network.orThrow
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import javax.inject.Inject

@Serializable
data class Member(
    val id: String,
    val relation: String,
    val name: String,
    val admin: Boolean,
    val you: Boolean,
)

/** Someone waiting for an admin to accept them. */
@Serializable
data class JoinRequest(
    val id: String,
    val relation: String,
    val name: String,
    val code: String = "",
    /** Already in the family, signing in on another phone. */
    val newPhone: Boolean = false,
)

@Serializable
data class FamilyName(val name: String)

@Serializable
data class Family(
    val family: FamilyName,
    val members: List<Member>,
    /** Empty unless you are an admin. */
    val requests: List<JoinRequest> = emptyList(),
)

interface FamilyApi {
    @GET("family")
    suspend fun family(): Family

    @POST("join-requests/{id}/approve")
    suspend fun approve(@Path("id") id: String): Response<Unit>

    @POST("join-requests/{id}/decline")
    suspend fun decline(@Path("id") id: String): Response<Unit>

    @PUT("members/{id}/role")
    suspend fun setRole(@Path("id") id: String, @Body body: RoleRequest): Response<Unit>

    @DELETE("members/{id}")
    suspend fun remove(@Path("id") id: String): Response<Unit>
}

@Serializable
data class RoleRequest(val role: String)

interface FamilyRepository {
    suspend fun family(): ApiResult<Family>
    suspend fun setAdmin(memberId: String, admin: Boolean): ApiResult<Unit>
    suspend fun remove(memberId: String): ApiResult<Unit>
    suspend fun answer(requestId: String, accept: Boolean): ApiResult<Unit>
}

class RemoteFamilyRepository @Inject constructor(
    private val api: FamilyApi,
) : FamilyRepository {
    override suspend fun family() = apiCall { api.family() }

    override suspend fun setAdmin(memberId: String, admin: Boolean) = apiCall {
        api.setRole(memberId, RoleRequest(if (admin) "admin" else "member")).orThrow()
    }

    override suspend fun remove(memberId: String) = apiCall { api.remove(memberId).orThrow() }

    override suspend fun answer(requestId: String, accept: Boolean) = apiCall {
        if (accept) api.approve(requestId).orThrow() else api.decline(requestId).orThrow()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class FamilyModule {
    @Binds
    abstract fun familyRepository(impl: RemoteFamilyRepository): FamilyRepository

    companion object {
        @Provides
        fun familyApi(retrofit: Retrofit): FamilyApi = retrofit.create(FamilyApi::class.java)
    }
}
