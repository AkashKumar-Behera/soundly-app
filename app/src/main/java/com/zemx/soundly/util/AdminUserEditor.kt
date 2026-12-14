package com.zemx.soundly.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** What the admin can change about one user. Every field is parsed defensively: the server sends nulls and 0/1 for booleans. */
data class AdminUser(
    val id: String, val name: String, val email: String, val role: String,
    val canRequestDirect: Boolean, val dailyLimit: Int, val proUntil: String?, val disabled: Boolean,
) {
    val isPro get() = !proUntil.isNullOrBlank()

    companion object {
        private fun JsonObject.text(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it != "null" }
        private fun JsonObject.flag(k: String): Boolean = (this[k] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.doubleOrNull?.let { d -> d != 0.0 } } ?: false
        private fun JsonObject.num(k: String): Int = (this[k] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0

        fun from(o: JsonObject) = AdminUser(
            o.text("id") ?: "", o.text("name") ?: "", o.text("email") ?: "", o.text("role") ?: "listener",
            o.flag("canRequestDirect"), o.num("dailyRequestLimit"), o.text("proUntil"), o.flag("disabled"),
        )

        /** Only the fields that differ, in the shape PATCH /api/admin/users/:id takes. Removing Pro sends an explicit null. */
        fun patch(from: AdminUser, to: AdminUser, now: java.time.Instant = java.time.Instant.now()): JsonObject = buildJsonObject {
            if (from.role != to.role) put("role", to.role)
            if (from.canRequestDirect != to.canRequestDirect) put("canRequestDirect", to.canRequestDirect)
            if (from.dailyLimit != to.dailyLimit) put("dailyRequestLimit", to.dailyLimit)
            if (from.disabled != to.disabled) put("disabled", to.disabled)
            if (from.isPro != to.isPro) {
                if (to.isPro) put("proUntil", java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(java.time.ZoneOffset.UTC).format(now.plus(java.time.Duration.ofDays(365))))
                else put("proUntil", JsonNull)
            }
        }
    }
}

/**
 * Optimistic editing of one user: a change shows at once, the server calls run one at a time, and each call sends the difference
 * between what the server last confirmed and what the screen wants now. A failed call rolls the screen back to the confirmed state,
 * so flipping a switch many times quickly can never crash or leave the two out of step.
 */
class AdminUserEditor(private val scope: CoroutineScope, initial: AdminUser, private val send: suspend (JsonObject) -> Unit, private val onError: (String) -> Unit = {}) {
    private val _state = MutableStateFlow(initial)
    val state: StateFlow<AdminUser> = _state
    private var confirmed = initial
    private val lock = Mutex()

    fun change(transform: (AdminUser) -> AdminUser) {
        _state.value = transform(_state.value)
        scope.launch {
            lock.withLock {
                val want = _state.value
                if (want == confirmed) return@withLock
                try {
                    send(AdminUser.patch(confirmed, want))
                    confirmed = want
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    _state.value = confirmed
                    onError(e.message?.takeIf { it.length < 60 } ?: "Could not save that change")
                }
            }
        }
    }
}
