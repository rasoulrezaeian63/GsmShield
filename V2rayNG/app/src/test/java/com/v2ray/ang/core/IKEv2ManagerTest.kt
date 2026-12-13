package com.v2ray.ang.core

import com.v2ray.ang.fmt.IKEv2Fmt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import java.io.IOException
import java.net.URI

class IKEv2ManagerTest {
    @Test
    fun panelAcceptsRemovingLastServerButRejectsMissingList() {
        assertEquals(0, IKEv2Manager.panelProfiles("""{"username":"u","password":"p","servers":[]}""").size)
        assertThrows(IllegalArgumentException::class.java) {
            IKEv2Manager.panelProfiles("""{"username":"u","password":"p"}""")
        }
    }

    @Test
    fun onlyUnreachableStandardPortCanRetryWithNatTraversal() {
        assertEquals(true, IKEv2CoreManager.retryOnNatPort("500", 6))
        assertEquals(false, IKEv2CoreManager.retryOnNatPort("4500", 6))
        assertEquals(false, IKEv2CoreManager.retryOnNatPort("1234", 6))
        for (status in listOf(null, 1, 2, 3, 4, 5, 7, 8)) {
            assertEquals(false, IKEv2CoreManager.retryOnNatPort("500", status))
        }
    }

    @Test
    fun vpnDelayUsesFallbackOnlyOnFailureAndNeverReportsFalseSuccess() = runBlocking {
        assertEquals(37L, IKEv2CoreManager.firstWorkingDelay { if (it) error("unexpected retry") else 37L })
        assertEquals(56L, IKEv2CoreManager.firstWorkingDelay { if (it) 56L else -1L })
        assertEquals(-1L, IKEv2CoreManager.firstWorkingDelay { -1L })
        assertEquals(1L, IKEv2CoreManager.firstWorkingDelay { 0L })
    }

    @Test
    fun nativeLoaderCanResolveStaticDeviceCallbacks() {
        val service = org.strongswan.android.logic.CharonVpnService::class.java
        for (name in listOf("getAndroidVersion", "getDeviceString")) {
            val method = service.getDeclaredMethod(name)
            assertEquals(true, java.lang.reflect.Modifier.isStatic(method.modifiers))
            assertEquals(String::class.java, method.returnType)
        }
    }

    @Test
    fun panelSelectionSurvivesRotationRenameAndReordering() {
        val original = IKEv2Manager.panelProfiles("""{"username":"a","password":"old","servers":[{"id":"37","name":"Test","address":"old.example.com"}]}""")
        val refreshed = IKEv2Manager.panelProfiles("""{"username":"b","password":"new","servers":[{"id":"99","name":"Test","address":"second.example.com"},{"id":"37","name":"Renamed","address":"new.example.com"}]}""")
        val selected = refreshed.getValue(original.keys.single())
        assertEquals("Renamed", selected.remarks)
        assertEquals("new", selected.password)
        assertEquals("new.example.com", selected.server)
    }
    @Test
    fun cancellingFetchCancelsNetworkCall() = runBlocking {
        lateinit var callback: Callback
        val call = mock<Call> {
            on { enqueue(any()) } doAnswer { invocation ->
                callback = invocation.getArgument(0)
                Unit
            }
        }
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            IKEv2Manager.awaitResponseBody(call)
        }

        job.cancelAndJoin()
        verify(call).cancel()
        callback.onFailure(call, IOException("cancelled"))
    }

    @Test
    fun successfulFetchReturnsResponseBody() = runBlocking {
        val call = mock<Call> {
            on { enqueue(any()) } doAnswer { invocation ->
                invocation.getArgument<Callback>(0).onResponse(
                    invocation.mock as Call,
                    response(200, "server list")
                )
                Unit
            }
        }

        assertEquals("server list", IKEv2Manager.awaitResponseBody(call))
    }

    @Test
    fun unsuccessfulFetchDoesNotReturnResponseBody() {
        val call = mock<Call> {
            on { enqueue(any()) } doAnswer { invocation ->
                invocation.getArgument<Callback>(0).onResponse(
                    invocation.mock as Call,
                    response(503, "unavailable")
                )
                Unit
            }
        }

        assertThrows(IOException::class.java) {
            runBlocking { IKEv2Manager.awaitResponseBody(call) }
        }
    }

    private fun response(code: Int, body: String): Response = Response.Builder()
        .request(Request.Builder().url("https://example.com").build())
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("test")
        .body(body.toResponseBody())
        .build()

    @Test
    fun subscriptionPreservesCredentialsAndNames() {
        val body = """{"username":"user@domain","password":"p@ss:#word","servers":[{"name":"Server #1","address":"vpn.example.com"},{"name":"Server 2","address":"vpn2.example.com"}]}"""

        val profiles = IKEv2Manager.parseSubscription(body)!!.lines().map(::URI)

        assertEquals(2, profiles.size)
        assertEquals("user@domain:p@ss:#word", profiles[0].userInfo)
        assertEquals("vpn.example.com", profiles[0].host)
        assertEquals("Server #1", profiles[0].fragment)
        assertEquals("vpn2.example.com", profiles[1].host)

        val parsed = IKEv2Fmt.parse(profiles[0].toASCIIString())!!
        assertEquals("user@domain", parsed.username)
        assertEquals("p@ss:#word", parsed.password)
        assertEquals("Server #1", parsed.remarks)
    }

    @Test
    fun subscriptionKeepsPercentEscapesInNames() {
        val body = """{"username":"user","password":"pass","servers":[{"name":"Server %20","address":"vpn.example.com"}]}"""

        val parsed = IKEv2Fmt.parse(IKEv2Manager.parseSubscription(body)!!)!!

        assertEquals("Server %20", parsed.remarks)
    }

    @Test
    fun subscriptionPreservesColonInUsername() {
        val body = """{"username":"name:part","password":"p:@%+word","servers":[{"name":"Server","address":"vpn.example.com"}]}"""

        val parsed = IKEv2Fmt.parse(IKEv2Manager.parseSubscription(body)!!)!!

        assertEquals("name:part", parsed.username)
        assertEquals("p:@%+word", parsed.password)
    }

    @Test
    fun subscriptionAcceptsLegacyEncodedCredentialSeparator() {
        val parsed = IKEv2Fmt.parse("ikev2://user%3Apassword@vpn.example.com")!!

        assertEquals("user", parsed.username)
        assertEquals("password", parsed.password)
    }

    @Test
    fun exportedProfilePreservesCredentialsAndRemarks() {
        val body = """{"username":"name:part","password":"p:@%+word","servers":[{"name":"Server %20 +","address":"vpn.example.com"}]}"""
        val original = IKEv2Fmt.parse(IKEv2Manager.parseSubscription(body)!!)!!

        val restored = IKEv2Fmt.parse("ikev2://${IKEv2Fmt.toUri(original)}")!!

        assertEquals(original.username, restored.username)
        assertEquals(original.password, restored.password)
        assertEquals(original.server, restored.server)
        assertEquals(original.remarks, restored.remarks)
    }

    @Test
    fun subscriptionUsesUpdatedCredentialsOnEachParse() {
        val first = """{"username":"user","password":"old","servers":[{"name":"Server","address":"vpn.example.com"}]}"""
        val second = """{"username":"user","password":"new","servers":[{"name":"Server","address":"vpn.example.com"}]}"""

        val original = IKEv2Fmt.parse(IKEv2Manager.parseSubscription(first)!!)!!
        val refreshed = IKEv2Fmt.parse(IKEv2Manager.parseSubscription(second)!!)!!

        assertEquals(original.server, refreshed.server)
        assertEquals("old", original.password)
        assertEquals("new", refreshed.password)
    }

    @Test
    fun subscriptionRejectsMissingCredentialsOrServers() {
        assertNull(IKEv2Manager.parseSubscription("""{"username":"","password":"p","servers":[{"address":"vpn.example.com"}]}"""))
        assertNull(IKEv2Manager.parseSubscription("""{"username":"u","password":"","servers":[{"address":"vpn.example.com"}]}"""))
        assertNull(IKEv2Manager.parseSubscription("""{"username":"u","password":"p","servers":[]}"""))
        assertNull(IKEv2Manager.parseSubscription("""{"username":"u","password":"p","servers":[{"address":""}]}"""))
    }
}
