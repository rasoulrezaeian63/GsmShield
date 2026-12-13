package org.strongswan.android.logic

import android.net.VpnService
import android.os.Build
import androidx.annotation.Keep
import java.security.KeyStore
import java.security.PrivateKey

@Keep
abstract class CharonVpnService : VpnService() {
    companion object {
        @JvmStatic fun getAndroidVersion(): String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        @JvmStatic fun getDeviceString(): String = "${Build.MANUFACTURER} ${Build.MODEL}"
    }

    abstract fun updateStatus(status: Int)

    external fun initializeCharon(builder: BuilderAdapter, logfile: String, appdir: String, byod: Boolean, ipv6: Boolean): Boolean
    external fun initiate(config: String)
    external fun deinitializeCharon()

    fun getTrustedCertificates(): Array<ByteArray> {
        val store = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        return store.aliases().asSequence().filter { it.startsWith("system:") }
            .mapNotNull { store.getCertificate(it)?.encoded }.toList().toTypedArray()
    }

    fun getUserCertificate(): Array<ByteArray>? = null
    fun getUserKey(): PrivateKey? = null

    @Keep
    inner class BuilderAdapter(private val session: String) {
        private var addresses = mutableListOf<Pair<String, Int>>()
        private var routes = mutableListOf<Pair<String, Int>>()
        private var dns = mutableListOf<String>()
        private var mtu = 1400
        private var previous: Builder? = null

        @Synchronized fun addAddress(address: String, prefix: Int) = addresses.add(address to prefix)
        @Synchronized fun addRoute(address: String, prefix: Int) = routes.add(address to prefix)
        @Synchronized fun addDnsServer(address: String) = dns.add(address)
        @Synchronized fun setMtu(value: Int): Boolean {
            mtu = value
            return true
        }

        private fun builder() = Builder().setSession(session).setMtu(mtu).apply {
            addresses.forEach { addAddress(it.first, it.second) }
            routes.forEach { addRoute(it.first, it.second) }
        }

        @Synchronized fun establish(): Int {
            val withoutDns = builder()
            val active = builder().apply { dns.forEach { addDnsServer(it) } }
            val descriptor = active.establish() ?: return -1
            previous = withoutDns
            addresses.clear()
            routes.clear()
            dns.clear()
            return descriptor.detachFd()
        }

        @Synchronized fun establishNoDns(): Int = previous?.establish()?.detachFd() ?: -1
    }
}
