package com.v2ray.ang.core

import com.v2ray.ang.dto.entities.ProfileItem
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

    fun start(service: CharonVpnService, profile: ProfileItem): Boolean {
        val configuration = settings(profile)
        val signal = CountDownLatch(1)
        synchronized(this) {
            if (owner != null) return false
            lastFailure = null
            try {
                System.loadLibrary("androidbridge")
                if (!service.initializeCharon(service.BuilderAdapter(profile.remarks), File(service.filesDir, "charon.log").path,
                        service.filesDir.path, false, true)) return false
                owner = service
                pending = signal
                service.initiate(configuration)
            } catch (error: LinkageError) {
                lastFailure = error.javaClass.simpleName
                return false
            }
        }
        return signal.await(45, TimeUnit.SECONDS) && connected && owner === service
    }

    fun status(service: CharonVpnService, code: Int) {
        if (owner !== service) return
        connected = code == 1
        if (code != 1) lastFailure = "IKEv2 status $code"
        pending?.countDown()
    }

    fun isRunning() = connected

    @Synchronized fun stop() {
        val service = owner ?: return
        owner = null
        connected = false
        pending?.countDown()
        pending = null
        service.deinitializeCharon()
    }
}
