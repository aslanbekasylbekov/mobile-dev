package com.aslanbek.fitclub.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

sealed interface ApiError {
    val userMessage: String

    data object NoConnection : ApiError {
        override val userMessage = "No internet connection. Check your network and try again."
    }

    data object Timeout : ApiError {
        override val userMessage = "The exercise server took too long to respond. Try again."
    }

    data object NotFound : ApiError {
        override val userMessage = "This exercise was not found on the server."
    }

    data class Server(val code: Int) : ApiError {
        override val userMessage = "The exercise server returned an error ($code). Try again later."
    }

    data object BadResponse : ApiError {
        override val userMessage = "The server sent data the app couldn't read."
    }

    data class Unknown(val cause: String?) : ApiError {
        override val userMessage = "Something went wrong while loading exercises."
    }
}

suspend fun <T> safeApiCall(call: suspend () -> T): ApiResult<T> =
    try {
        ApiResult.Success(call())
    } catch (e: CancellationException) {
        throw e
    } catch (e: SocketTimeoutException) {
        ApiResult.Failure(ApiError.Timeout)
    } catch (e: IOException) {
        ApiResult.Failure(ApiError.NoConnection)
    } catch (e: HttpException) {
        ApiResult.Failure(if (e.code() == 404) ApiError.NotFound else ApiError.Server(e.code()))
    } catch (e: SerializationException) {
        ApiResult.Failure(ApiError.BadResponse)
    } catch (e: Exception) {
        ApiResult.Failure(ApiError.Unknown(e.message))
    }
