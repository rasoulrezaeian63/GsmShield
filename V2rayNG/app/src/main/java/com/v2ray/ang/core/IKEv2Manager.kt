package com.v2ray.ang.core

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.gson.Gson
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.IKEv2Server
import com.v2ray.ang.dto.IKEv2ServerList
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.PhonixPolicy
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Manager for IKEv2/IPsec VPN connections.
 * Fetches server list from remote URL and manages connection state.
 */
object IKEv2Manager {
    private const val TAG = "IKEv2Manager"
    private const val SNAPSHOT = "ikev2_panel_snapshot_v1"
    const val PANEL_PREFIX = "ikev2-panel:"

    fun schedulePanelRefresh(context: Context) {
        try {
            val work = PeriodicWorkRequestBuilder<PanelWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(SNAPSHOT, ExistingPeriodicWorkPolicy.KEEP, work)
        } catch (error: RuntimeException) {
            LogUtil.e(TAG, "Schedule panel refresh", error)
        }
    }

    internal fun panelProfiles(body: String): Map<String, ProfileItem> {
        val panel = gson.fromJson(body, IKEv2ServerList::class.java)
        require(!panel.username.isNullOrBlank() && !panel.password.isNullOrEmpty())
        val servers = requireNotNull(panel.servers)
        val profiles = linkedMapOf<String, ProfileItem>()
        for (row in servers) {
            val host = URI("ikev2", null, row.address, -1, null, null, null).host
            require(!host.isNullOrBlank() && host == row.address)
            val identity = row.id?.trim()?.takeIf { it.isNotEmpty() }?.let { "id:$it" } ?: "host:${host.lowercase()}"
            val guid = PANEL_PREFIX + UUID.nameUUIDFromBytes(identity.toByteArray(Charsets.UTF_8))
            require(guid !in profiles)
            profiles[guid] = ProfileItem.create(EConfigType.IKEV2).apply {
                server = host
                serverPort = "500"
                remarks = row.name?.trim().orEmpty().ifEmpty { host }
                username = panel.username
                password = panel.password
            }
        }
        return profiles
    }

    fun panelCandidates(): Map<String, ProfileItem> {
        if (PhonixPolicy.allowedSubs().none { it.subscription.enabled }) return emptyMap()
        val snapshot = MmkvManager.decodeSettingsString(SNAPSHOT) ?: return emptyMap()
        return try {
            panelProfiles(snapshot)
        } catch (error: Exception) {
            LogUtil.e(TAG, "Invalid stored panel", IllegalArgumentException(error.javaClass.simpleName))
            emptyMap()
        }
    }

    private val panelLock = Mutex()
    private val revision = MutableStateFlow(0L)
    val panelRevision = revision.asStateFlow()

    suspend fun refreshPanel(context: Context): Boolean = withContext(Dispatchers.IO) {
        panelLock.withLock {
            try {
                if (PhonixPolicy.allowedSubs().none { it.subscription.enabled }) return@withLock true
                val request = Request.Builder().url(AppConfig.IKEV2_DEFAULT_SERVER_LIST_URL)
                    .header("Cache-Control", "no-cache").build()
                val body = awaitResponseBody(httpClient.newCall(request)) ?: throw IOException("Empty panel")
                panelProfiles(body)
                val subscriptions = PhonixPolicy.allowedSubs()
                if (subscriptions.none { it.subscription.enabled }) return@withLock true
                currentCoroutineContext().ensureActive()
                check(MmkvManager.encodeSettings(SNAPSHOT, body))
                revision.value++
                subscriptions.forEach { sub ->
                    com.v2ray.ang.helper.MessageHelper.sendMsg2UI(context, AppConfig.MSG_SERVERS_CHANGED, sub.guid)
                }
                true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                LogUtil.e(TAG, "Refresh IKEv2 panel", IOException(error.javaClass.simpleName))
                false
            }
        }
    }

    class PanelWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result =
            if (refreshPanel(applicationContext)) Result.success() else Result.retry()
    }
    
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    
    private val gson = Gson()

    /**
     * Fetches the server list from the given URL and converts to subscription format.
     * Returns a string with one ikev2:// URI per line.
     * @param url The URL to fetch from, or null to use default
     * @return Subscription content string or null if fetch failed
     */
    suspend fun fetchServerListAsSubscription(context: Context, url: String? = null): String? = withContext(Dispatchers.IO) {
        try {
            val fetchUrl = url ?: MmkvManager.decodeSettingsString(AppConfig.PREF_IKEV2_SERVER_LIST_URL).orEmpty()
                .ifEmpty { AppConfig.IKEV2_DEFAULT_SERVER_LIST_URL }
            
            LogUtil.d(TAG, "Fetching IKEv2 server list")
            
            val request = Request.Builder()
                .url(fetchUrl)
                .get()
                .build()
            
            val body = awaitResponseBody(httpClient.newCall(request))
            if (body.isNullOrEmpty()) {
                LogUtil.e(TAG, "Empty IKEv2 server list response")
                return@withContext null
            }
            parseSubscription(body)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            LogUtil.e(TAG, "Network error fetching IKEv2 server list", IOException(e.javaClass.simpleName))
            null
        } catch (e: Exception) {
            LogUtil.e(TAG, "Error fetching IKEv2 server list", IllegalArgumentException(e.javaClass.simpleName))
            null
        }
    }

    internal suspend fun awaitResponseBody(call: Call): String? = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val body = response.use {
                        if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                        it.body?.string()
                    }
                    continuation.resume(body)
                } catch (e: IOException) {
                    continuation.resumeWithException(e)
                }
            }
        })
    }

    internal fun parseSubscription(body: String): String? {
        return try {
            val serverList = gson.fromJson(body, IKEv2ServerList::class.java) ?: return null
            val username = serverList.username
            val password = serverList.password
            val servers = serverList.servers
            if (username.isNullOrBlank() || password.isNullOrEmpty() || servers.isNullOrEmpty()) return null
            if (servers.any { it.address.isNullOrBlank() }) return null
            servers.joinToString("\n") { server ->
                val uri = URI("ikev2", username, server.address, -1, null, null, server.name)
                val userInfo = uri.rawUserInfo.replace(":", "%3A")
                val encodedPassword = URI("ikev2", password, server.address, -1, null, null, null).rawUserInfo
                "ikev2://$userInfo:$encodedPassword@${uri.rawAuthority.substringAfterLast('@')}" +
                    (uri.rawFragment?.let { "#$it" } ?: "")
            }
        } catch (e: Exception) {
            LogUtil.e(TAG, "Failed to parse IKEv2 server list", IllegalArgumentException(e.javaClass.simpleName))
            null
        }
    }
    
    /**
     * Fetches the server list from the configured URL.
     * @return IKEv2ServerList or null if fetch failed
     */
    suspend fun fetchServerList(context: Context): IKEv2ServerList? = withContext(Dispatchers.IO) {
        try {
            val url = MmkvManager.decodeSettingsString(AppConfig.PREF_IKEV2_SERVER_LIST_URL).orEmpty()
                .ifEmpty { AppConfig.IKEV2_DEFAULT_SERVER_LIST_URL }
            
            Log.d(TAG, "Fetching IKEv2 server list from: $url")
            
            val request = Request.Builder()
                .url(url)
                .get()
                .build()
            
            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.e(TAG, "Failed to fetch server list: ${response.code}")
                return@withContext null
            }
            
            val body = response.body?.string()
            if (body.isNullOrEmpty()) {
                Log.e(TAG, "Empty response body")
                return@withContext null
            }
            
            Log.d(TAG, "Server list fetched successfully")
            gson.fromJson(body, IKEv2ServerList::class.java)
        } catch (e: IOException) {
            Log.e(TAG, "Network error fetching server list", e)
            null
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing server list", e)
            null
        }
    }
    
    /**
     * Creates an IKEv2 connection URI for a server.
     * Format: ikev2://[username:password@]server_address
     */
    fun createConnectionUri(server: IKEv2Server, username: String, password: String): String {
        return "ikev2://$username:$password@${server.address}"
    }
    
    /**
     * Parses an IKEv2 URI and extracts connection details.
     */
    fun parseIKEv2Uri(uri: String): IKEv2ConnectionInfo? {
        try {
            if (!uri.startsWith("ikev2://")) {
                return null
            }
            
            val withoutScheme = uri.removePrefix("ikev2://")
            
            // Parse username:password@server format
            val atIndex = withoutScheme.lastIndexOf('@')
            if (atIndex == -1) {
                // No credentials in URI
                return IKEv2ConnectionInfo(
                    server = withoutScheme,
                    username = "",
                    password = ""
                )
            }
            
            val server = withoutScheme.substring(atIndex + 1)
            val credentials = withoutScheme.substring(0, atIndex)
            val colonIndex = credentials.indexOf(':')
            
            return if (colonIndex != -1) {
                IKEv2ConnectionInfo(
                    server = server,
                    username = credentials.substring(0, colonIndex),
                    password = credentials.substring(colonIndex + 1)
                )
            } else {
                IKEv2ConnectionInfo(
                    server = server,
                    username = credentials,
                    password = ""
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing IKEv2 URI", e)
            return null
        }
    }
}

/**
 * Connection information extracted from IKEv2 URI.
 */
data class IKEv2ConnectionInfo(
    val server: String,
    val username: String,
    val password: String
)
