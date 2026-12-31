package com.drliki.MusicLi.data.explore

import kotlinx.coroutines.CancellationException

/**
 * Like [runCatching], except [CancellationException] is always rethrown so structured
 * concurrency cancellation is never converted into a UI-visible failure.
 */
internal inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (ce: CancellationException) {
        throw ce
    } catch (err: Throwable) {
        Result.failure(err)
    }
