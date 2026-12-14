package com.zemx.soundly

import com.zemx.soundly.util.AdminUser
import com.zemx.soundly.util.AdminUserEditor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminUserEditorTest {
    private fun user(json: String) = AdminUser.from(Json.parseToJsonElement(json).jsonObject)
    private val base = user("""{"id":"u1","name":"Maya","email":"m@x.com","role":"member","canRequestDirect":0,"dailyRequestLimit":5,"proUntil":null,"disabled":0}""")

    @Test fun parsesNullsAndZeroOne() {
        val u = user("""{"id":"u1","name":null,"role":null,"canRequestDirect":1,"dailyRequestLimit":null,"proUntil":null,"disabled":true}""")
        assertEquals("", u.name); assertEquals("listener", u.role); assertTrue(u.canRequestDirect); assertEquals(0, u.dailyLimit); assertFalse(u.isPro); assertTrue(u.disabled)
        assertFalse(user("""{"id":"x"}""").isPro)
    }

    @Test fun proOffSendsExplicitNull() {
        val on = base.copy(proUntil = "pending")
        val patch = AdminUser.patch(base, on)
        assertTrue(patch["proUntil"].toString().startsWith("\""))
        val off = AdminUser.patch(on.copy(proUntil = "2030-01-01 00:00:00"), on.copy(proUntil = null))
        assertEquals(JsonNull, off["proUntil"])
        assertEquals(1, off.size)
    }

    @Test fun enableThenDisableProQuicklyNeverCrashesAndEndsConfirmed() = runBlocking {
        val sent = mutableListOf<JsonObject>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ed = AdminUserEditor(scope, base, send = { delay(20); synchronized(sent) { sent += it } })
        repeat(9) { i -> ed.change { it.copy(proUntil = if (i % 2 == 0) "pending" else null) } }
        delay(600)
        assertTrue(ed.state.value.isPro)
        assertTrue(sent.isNotEmpty())
        ed.change { it.copy(proUntil = null) }
        delay(200)
        assertFalse(ed.state.value.isPro)
        assertEquals(JsonNull, sent.last()["proUntil"])
    }

    @Test fun failureRollsBackAndReportsInsteadOfCrashing() = runBlocking {
        val errors = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ed = AdminUserEditor(scope, base, send = { throw IllegalStateException("boom") }, onError = { errors += it })
        ed.change { it.copy(role = "admin", disabled = true) }
        assertEquals("admin", ed.state.value.role)
        delay(200)
        assertEquals("member", ed.state.value.role); assertFalse(ed.state.value.disabled)
        assertEquals(1, errors.size)
    }
}
