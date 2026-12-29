package com.homemate.app.feature.home.data

import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.network.apiCall
import com.homemate.app.feature.bills.data.Bill
import com.homemate.app.feature.bills.data.Person
import com.homemate.app.feature.bills.data.Totals
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.GET
import javax.inject.Inject

@Serializable
data class Activity(
    val id: String,
    val action: String,
    val actor: Person?,
    val target: Person?,
    val name: String,
    val date: String,
)

@Serializable
data class RecentGrocery(
    val id: String,
    /** "added" or "bought". */
    val kind: String,
    val name: String,
    val person: Person?,
    val date: String,
)

@Serializable
data class GrocerySummary(
    val total: Int,
    val low: Int,
    val out: Int,
    val shopping: Int,
    val recent: List<RecentGrocery>,
)

@Serializable
data class HomeSummary(
    val bills: Totals,
    val groceries: GrocerySummary,
    val nextBills: List<Bill>,
    val activity: List<Activity>,
)

interface HomeApi {
    @GET("home")
    suspend fun home(): HomeSummary
}

interface HomeRepository {
    suspend fun home(): ApiResult<HomeSummary>
}

class RemoteHomeRepository @Inject constructor(private val api: HomeApi) : HomeRepository {
    override suspend fun home() = apiCall { api.home() }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class HomeModule {
    @Binds
    abstract fun homeRepository(impl: RemoteHomeRepository): HomeRepository

    companion object {
        @Provides
        fun homeApi(retrofit: Retrofit): HomeApi = retrofit.create(HomeApi::class.java)
    }
}
