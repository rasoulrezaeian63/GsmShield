package com.v2ray.ang.handler

import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.IPAPIInfo
import com.v2ray.ang.dto.UrlContentRequest
import com.v2ray.ang.util.HttpUtil
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.LogUtil
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

object SpeedtestManager {
    private val replyTime = Regex("""\btime[=<]\s*(\d+(?:[.,]\d+)?)\s*ms\b""")

    internal fun pingDelay(output: String, fallback: () -> Long): Long =
        replyTime.find(output)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
            ?.roundToLong()?.coerceAtLeast(1L) ?: fallback()

    fun ikev2ListDelay(guid: String, host: String): Long {
        if (host.isBlank()) return -1L
        val output = try {
            val address = InetAddress.getByName(host).hostAddress ?: return -1L
            val binary = if (':' in address) "/system/bin/ping6" else "/system/bin/ping"
            val process = ProcessBuilder(binary, "-n", "-c", "1", "-W", "2", address)
                .redirectErrorStream(true).start()
            try {
                if (process.waitFor(3, TimeUnit.SECONDS) && process.exitValue() == 0) {
                    process.inputStream.bufferedReader().use { it.readText() }
                } else ""
            } finally {
                process.destroy()
            }
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            return -1L
        } catch (error: Exception) {
            LogUtil.e(AppConfig.TAG, "IKEv2 list ping failed guid=$guid", error)
            ""
        }
        return pingDelay(output) { socketConnectTime(host, 443, 1500) }
    }


    data class RemoteEndpointInfo(
        val country: String?,
        val ipAddress: String?,
    )

    /**
     * Measures the time taken to establish a TCP connection to a given URL and port.
     *
     * @param url The URL to connect to.
     * @param port The port to connect to.
     * @return The connection time in milliseconds, or -1 if the connection failed.
     */
    fun socketConnectTime(url: String, port: Int, timeoutMs: Int = 1500): Long {
        var socket: Socket? = null
        val start = System.currentTimeMillis()

        try {
            socket = Socket()
            socket.connect(InetSocketAddress(url, port), timeoutMs)

            return System.currentTimeMillis() - start
        } catch (e: UnknownHostException) {
            LogUtil.e(AppConfig.TAG, "Unknown host: $url", e)
        } catch (e: IOException) {
            LogUtil.e(AppConfig.TAG, "socketConnectTime IOException: ${e.message}")
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to establish socket connection to $url:$port", e)
        } finally {
            socket?.let { s ->
                try {
                    if (!s.isClosed) {
                        s.close()
                    }
                } catch (closeEx: IOException) {
                }
            }
        }
        return -1
    }

    fun getRemoteIPInfo(): RemoteEndpointInfo? {
        val url = MmkvManager.decodeSettingsString(AppConfig.PREF_IP_API_URL)
            .takeIf { !it.isNullOrBlank() } ?: AppConfig.IP_API_URL

        val proxyUsername = SettingsManager.getSocksUsername()
        val proxyPassword = SettingsManager.getSocksPassword()
        val httpPort = SettingsManager.getHttpPort()
        if (httpPort == 0) return null
        val content = HttpUtil.getUrlContent(
            UrlContentRequest(
                url = url,
                timeout = 5000,
                httpPort = httpPort,
                proxyUsername = proxyUsername,
                proxyPassword = proxyPassword
            )
        ) ?: return null
        val ipInfo = JsonUtil.fromJsonSafe(content, IPAPIInfo::class.java) ?: return null

        val ip = listOf(
            ipInfo.ip,
            ipInfo.clientIp,
            ipInfo.ip_addr,
            ipInfo.query
        ).firstOrNull { !it.isNullOrBlank() }

        val country = listOf(
            ipInfo.country_code,
            ipInfo.country,
            ipInfo.countryCode,
            ipInfo.location?.country_code
        ).firstOrNull { !it.isNullOrBlank() }

        return RemoteEndpointInfo(
            country = country,
            ipAddress = ip,
        )
    }
}
