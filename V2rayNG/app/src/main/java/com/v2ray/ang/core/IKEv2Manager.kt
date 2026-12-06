package com.v2ray.ang.core

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.IKEv2Server
import com.v2ray.ang.dto.IKEv2ServerList
import com.v2ray.ang.handler.MmkvManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Manager for IKEv2/IPsec VPN connections.
 * Fetches server list from remote URL and manages connection state.
 */
object IKEv2Manager {
    private const val TAG = "IKEv2Manager"
    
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
            
            Log.d(TAG, "Fetching IKEv2 server list from: $fetchUrl")
            
            val request = Request.Builder()
                .url(fetchUrl)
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
            
            val serverList = gson.fromJson(body, IKEv2ServerList::class.java)
            if (serverList?.servers.isNullOrEmpty()) {
                Log.e(TAG, "No servers in response")
                return@withContext null
            }
            
            // Convert to subscription format: one ikev2:// URI per line
            val username = serverList.username ?: ""
            val password = serverList.password ?: ""
            
            val subscription = serverList.servers.joinToString("\n") { server ->
                val remarks = server.name?.let { "#$it" } ?: ""
                "ikev2://$username:$password@${server.address}$remarks"
            }
            
            Log.d(TAG, "Server list converted to subscription format: ${serverList.servers.size} servers")
            subscription
        } catch (e: IOException) {
            Log.e(TAG, "Network error fetching server list", e)
            null
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing server list", e)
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
