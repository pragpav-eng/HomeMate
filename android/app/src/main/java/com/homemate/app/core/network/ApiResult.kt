package com.homemate.app.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>

    /** The server said no. The message is written for the user. */
    data class Rejected(val message: String, val code: String = "") : ApiResult<Nothing>

    data object NoConnection : ApiResult<Nothing>
}

@Serializable
private data class ErrorBody(val error: ErrorDetail)

@Serializable
private data class ErrorDetail(val code: String, val message: String)

private val errorJson = Json { ignoreUnknownKeys = true }

private const val UNEXPECTED = "Something went wrong. Please try again."

fun errorMessage(body: String?): String = try {
    errorJson.decodeFromString<ErrorBody>(body.orEmpty()).error.message
} catch (_: SerializationException) {
    UNEXPECTED
}

fun errorCode(body: String?): String = try {
    errorJson.decodeFromString<ErrorBody>(body.orEmpty()).error.code
} catch (_: SerializationException) {
    ""
}

/** For calls with no reply body, so a refusal is not mistaken for success. */
fun Response<Unit>.orThrow() {
    if (!isSuccessful) throw HttpException(this)
}

suspend fun <T> apiCall(block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Success(block())
} catch (e: HttpException) {
    val body = e.response()?.errorBody()?.string()
    ApiResult.Rejected(errorMessage(body), errorCode(body))
} catch (_: SerializationException) {
    ApiResult.Rejected(UNEXPECTED)
} catch (_: IOException) {
    ApiResult.NoConnection
}
