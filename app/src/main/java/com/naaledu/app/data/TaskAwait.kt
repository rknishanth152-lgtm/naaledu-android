package com.naaledu.app.data

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Pure-coroutine bridge for Play Services / Firebase Tasks without extra dependencies. */
internal suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isCanceled) {
            cont.cancel()
        } else {
            val error = task.exception
            if (error != null) {
                cont.resumeWithException(error)
            } else {
                @Suppress("UNCHECKED_CAST")
                cont.resume(task.result as T)
            }
        }
    }
}
