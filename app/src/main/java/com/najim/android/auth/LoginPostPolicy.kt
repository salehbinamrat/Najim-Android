package com.najim.android.auth

/** A POST reply is not login evidence. Only these outcomes admit independent reads. */
internal object LoginPostPolicy {
    fun canVerify(result: ExchangeResult): Boolean = when (result) {
        is ExchangeResult.Received -> result.statusCode in 200..399
        ExchangeResult.TransportFailure, ExchangeResult.ResponseTooLarge -> true
        ExchangeResult.NetworkChanged, ExchangeResult.UnsupportedEndpoint -> false
    }
}

/** Shared by the two paths of one worker-thread attempt, consumed before I/O. */
internal class LoginSubmissionGate {
    private val consumed = java.util.concurrent.atomic.AtomicBoolean(false)
    val attempted: Boolean get() = consumed.get()

    fun submit(action: () -> ExchangeResult): ExchangeResult =
        if (consumed.compareAndSet(false, true)) action()
        else ExchangeResult.UnsupportedEndpoint
}
