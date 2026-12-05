package com.commentx.ai.core

import java.io.IOException

enum class ErrorKind { NETWORK, TIMEOUT, UNAUTHORIZED, RATE_LIMITED, SERVER, INVALID, NOT_CONFIGURED, UNKNOWN }

/** Failure with a message that is safe to show to the user. */
class AppException(
    val kind: ErrorKind,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Thrown from an OkHttp interceptor (must be an IOException) when no backend URL has been set. */
class NotConfiguredException : IOException("Backend URL not configured")

fun Throwable.userMessage(): String =
    (this as? AppException)?.message ?: "Something went wrong. Please try again."

fun Throwable.errorKind(): ErrorKind = (this as? AppException)?.kind ?: ErrorKind.UNKNOWN
