package com.commentx.ai.data.remote

import com.commentx.ai.BuildConfig
import com.commentx.ai.core.AppException
import com.commentx.ai.core.ErrorKind
import com.commentx.ai.core.NotConfiguredException
import com.commentx.ai.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Applies the user's runtime settings to every request:
 *  - optional backend URL override (Settings → AI backend),
 *  - "Authorization: Bearer <access key>" (key is stored encrypted, never in the APK).
 * Runs on OkHttp's dispatcher threads, so blocking on a DataStore read is fine.
 */
@Singleton
class ApiConfigInterceptor @Inject constructor(private val settings: SettingsRepository) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val s = runBlocking { settings.settings.first() }
        var request = chain.request()

        s.baseUrlOverride.toHttpUrlOrNull()?.let { base ->
            val path = request.url.encodedPath.trimStart('/')
            request = request.newBuilder().url(base.newBuilder().addPathSegments(path).build()).build()
        }
        if (request.url.host == "api.example.com") throw NotConfiguredException()

        if (s.accessToken.isNotBlank()) {
            request = request.newBuilder().header("Authorization", "Bearer ${s.accessToken}").build()
        }
        return chain.proceed(request)
    }
}

internal fun defaultBaseUrl(): String =
    BuildConfig.API_BASE_URL.let { if (it.endsWith("/")) it else "$it/" }

/** Runs a network call and converts every failure into an [AppException] with a user-safe message. */
internal suspend fun <T> safeApiCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e.toAppException())
}

/** OkHttp wraps a non-IO exception thrown by an interceptor in an IOException ("canceled due to ..."). */
private fun Throwable.findNotConfigured(): NotConfiguredException? {
    var t: Throwable? = this
    var depth = 0
    while (t != null && depth++ < 6) {
        if (t is NotConfiguredException) return t
        t.suppressed.firstOrNull { it is NotConfiguredException }?.let { return it as NotConfiguredException }
        t = t.cause
    }
    return null
}

internal fun Throwable.toAppException(): AppException {
    if (this is AppException) return this
    if (findNotConfigured() != null) {
        return AppException(ErrorKind.NOT_CONFIGURED, "Set your backend URL in Settings → AI backend first.", this)
    }
    return mapKnown()
}

private fun Throwable.mapKnown(): AppException = when (this) {
    is HttpException -> when (code()) {
        401, 403 -> AppException(ErrorKind.UNAUTHORIZED, "Your access key was rejected. Check it in Settings → AI backend.", this)
        429 -> AppException(ErrorKind.RATE_LIMITED, "You're sending requests too quickly. Wait a minute and try again.", this)
        400, 413, 422 -> AppException(ErrorKind.INVALID, "The service couldn't process this post. Try trimming or editing the text.", this)
        in 500..599 -> AppException(ErrorKind.SERVER, "The AI service is having trouble. Please try again shortly.", this)
        else -> AppException(ErrorKind.UNKNOWN, "Unexpected response from the service (${code()}).", this)
    }
    is SocketTimeoutException -> AppException(ErrorKind.TIMEOUT, "The AI took too long to respond. Please try again.", this)
    is IOException -> AppException(ErrorKind.NETWORK, "No connection. Check your internet and try again.", this)
    is SerializationException, is IllegalArgumentException ->
        AppException(ErrorKind.SERVER, "The service sent a response I couldn't read. Please try again.", this)
    else -> AppException(ErrorKind.UNKNOWN, "Something went wrong. Please try again.", this)
}
