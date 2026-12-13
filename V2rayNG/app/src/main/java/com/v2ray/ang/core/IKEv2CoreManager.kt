package com.v2ray.ang.core

import com.v2ray.ang.dto.entities.ProfileItem
import android.net.Network
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.Proxy
import kotlin.coroutines.resume
import org.strongswan.android.logic.CharonVpnService
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object IKEv2CoreManager {
    @Volatile private var owner: CharonVpnService? = null
    @Volatile private var pending: CountDownLatch? = null
    @Volatile private var connected = false
    @Volatile var lastFailure: String? = null
        private set

    internal fun settings(profile: ProfileItem): String {
        fun quote(value: String?): String {
            require(!value.isNullOrEmpty() && value.none { it.code < 32 })
            return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        }
        val host = quote(profile.server)
        val port = profile.serverPort?.toIntOrNull() ?: 500
        require(port in 1..65535)
        return "global {\n crl = yes\n ocsp = yes\n}\nconnection {\n type = ikev2-eap\n server = $host\n remote_id = $host\n port = $port\n username = ${quote(profile.username)}\n password = ${quote(profile.password)}\n certreq = yes\n}\n"
    }

    internal fun retryOnNatPort(port: String?, status: Int?): Boolean =
        (port == null || port == "500") && status == 6

    @Volatile private var failureCode: Int? = null
    @Volatile private var generation = 0L

    fun start(service: CharonVpnService, profile: ProfileItem): Boolean {
        val token = generation
        if (attempt(service, profile, token)) return true
        val retry = synchronized(this) {
            if (owner !== service || !retryOnNatPort(profile.serverPort, failureCode)) return false
            release()
            profile.copy(serverPort = "4500")
        }
        return attempt(service, retry, token)
    }

    private fun attempt(service: CharonVpnService, profile: ProfileItem, token: Long): Boolean {
        val configuration = settings(profile)
        val signal = CountDownLatch(1)
        synchronized(this) {
            if (generation != token || owner != null) {
                lastFailure = "IKEv2 E01"
                return false
            }
            failureCode = null
            lastFailure = null
            try {
                System.loadLibrary("androidbridge")
                if (!service.initializeCharon(service.BuilderAdapter(profile.remarks), File(service.filesDir, "charon.log").path,
                        service.filesDir.path, false, true)) {
                    lastFailure = "IKEv2 E02"
                    return false
                }
                owner = service
                pending = signal
                service.initiate(configuration)
            } catch (error: LinkageError) {
                lastFailure = error.javaClass.simpleName
                return false
            }
        }
        val signalled = signal.await(45, TimeUnit.SECONDS)
        if (!signalled) lastFailure = "IKEv2 UDP ${profile.serverPort ?: 500} (45 s)"
        return signalled && connected && owner === service
    }

    fun status(service: CharonVpnService, code: Int) {
        if (owner !== service) return
        connected = code == 1
        if (code != 1) {
            failureCode = code
            lastFailure = "IKEv2 status $code"
        }
        pending?.countDown()
    }

    fun isRunning() = connected

    internal suspend fun firstWorkingDelay(probe: suspend (Boolean) -> Long): Long {
        val primary = probe(false)
        return if (primary >= 0) primary.coerceAtLeast(1) else {
            val alternate = probe(true)
            if (alternate >= 0) alternate.coerceAtLeast(1) else -1
        }
    }

    suspend fun measureDelay(network: Network): Long {
        val client = OkHttpClient.Builder()
            .proxy(Proxy.NO_PROXY)
            .socketFactory(network.socketFactory)
            .dns(object : okhttp3.Dns {
                override fun lookup(hostname: String) = network.getAllByName(hostname).toList()
            })
            .followRedirects(false)
            .callTimeout(2, TimeUnit.SECONDS)
            .build()
        return firstWorkingDelay { alternate ->
            try {
                val request = Request.Builder().url(SettingsManager.getDelayTestUrl(alternate)).build()
                suspendCancellableCoroutine<Long> { continuation ->
                    val call = client.newCall(request)
                    continuation.invokeOnCancellation { call.cancel() }
                    val start = System.nanoTime()
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, error: IOException) {
                            if (continuation.isActive) {
                                LogUtil.e("IKEv2", "VPN delay probe failed", IOException(error.javaClass.simpleName))
                                continuation.resume(-1L)
                            }
                        }

                        override fun onResponse(call: Call, response: Response) {
                            val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
                            continuation.resume(response.use { if (it.isSuccessful) elapsed else -1L })
                        }
                    })
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalArgumentException) {
                LogUtil.e("IKEv2", "Invalid VPN delay endpoint", IllegalArgumentException(error.javaClass.simpleName))
                -1L
            }
        }
    }

    @Synchronized fun stop() {
        generation++
        release()
    }

    private fun release() {
        val service = owner ?: return
        owner = null
        connected = false
        pending?.countDown()
        pending = null
        service.deinitializeCharon()
    }
}
