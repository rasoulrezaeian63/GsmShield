package com.v2ray.ang.core

import android.content.Context
import android.os.ParcelFileDescriptor
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.util.LogUtil
import java.io.File

/**
 * Manages IKEv2/IPsec VPN connections using strongSwan native libraries via JNI.
 * 
 * This manager handles the lifecycle of IKEv2 connections by:
 * 1. Initializing the strongSwan charon daemon via JNI
 * 2. Creating and managing IKEv2 connection profiles
 * 3. Routing traffic through the VPN tunnel interface
 * 4. Monitoring connection state and handling errors
 * 
 * Note: Requires strongSwan native libraries (libcharon.so, libstrongswan.so, etc.)
 * to be present in jniLibs directories.
 */
object IKEv2CoreManager {
    private const val TAG = "IKEv2Core"
    
    @Volatile
    private var isInitialized = false
    
    @Volatile
    private var isConnected = false
    
    @Volatile
    var lastFailure: String? = null
        private set
    
    /**
     * Checks if IKEv2 is supported on this device.
     * @return true if strongSwan native libraries are available
     */
    fun isSupported(context: Context): Boolean {
        return IKEv2NativeBridge.isAvailable()
    }
    
    /**
     * Starts an IKEv2 connection from a ProfileItem.
     * @param context Application context
     * @param config Profile configuration
     * @param vpnInterface VPN interface descriptor for routing traffic
     * @return true if started successfully
     */
    @Synchronized
    fun start(context: Context, config: ProfileItem, vpnInterface: ParcelFileDescriptor?): Boolean {
        stop()
        lastFailure = null
        
        if (config.configType != EConfigType.IKEV2) {
            lastFailure = "Not an IKEv2 profile"
            return false
        }
        
        if (!IKEv2NativeBridge.isAvailable()) {
            LogUtil.w(TAG, "strongSwan native libraries not available")
            lastFailure = "strongSwan libraries not found"
            return false
        }
        
        if (vpnInterface == null) {
            LogUtil.w(TAG, "VPN interface descriptor is null")
            lastFailure = "VPN interface not available"
            return false
        }
        
        try {
            // Initialize charon daemon if not already done
            if (!isInitialized) {
                val appDir = context.filesDir.absolutePath
                val logFile = File(context.filesDir, "ikev2.log").absolutePath
                
                if (!IKEv2NativeBridge.initializeCharon(appDir, logFile)) {
                    lastFailure = "Failed to initialize charon daemon"
                    return false
                }
                isInitialized = true
                LogUtil.i(TAG, "Charon daemon initialized")
            }
            
            // Extract connection parameters
            val server = config.server ?: ""
            val username = (config.username ?: "").ifEmpty { "user" }
            val password = config.password.orEmpty().ifEmpty { "password" }
            val tunFd = vpnInterface.fd
            
            LogUtil.i(TAG, "Initiating IKEv2 connection to $server")
            
            // Start the connection
            if (!IKEv2NativeBridge.initiateConnection(server, username, password, tunFd)) {
                lastFailure = "Failed to initiate connection"
                return false
            }
            
            isConnected = true
            LogUtil.i(TAG, "IKEv2 connection established: $server")
            return true
            
        } catch (e: Exception) {
            LogUtil.e(TAG, "Failed to start IKEv2", e)
            lastFailure = e.message ?: "Unknown error"
            stop()
            return false
        }
    }
    
    /**
     * Stops the IKEv2 connection.
     */
    @Synchronized
    fun stop() {
        if (isConnected) {
            try {
                IKEv2NativeBridge.terminateConnection()
                isConnected = false
                LogUtil.i(TAG, "IKEv2 connection terminated")
            } catch (e: Exception) {
                LogUtil.e(TAG, "Error terminating IKEv2 connection", e)
            }
        }
    }
    
    /**
     * Checks if IKEv2 connection is running.
     */
    fun isRunning(): Boolean = isConnected
    
    /**
     * Gets the current connection state.
     */
    fun getConnectionState(): String {
        return try {
            IKEv2NativeBridge.getConnectionState()
        } catch (e: Exception) {
            LogUtil.e(TAG, "Error getting connection state", e)
            "ERROR"
        }
    }
    
    /**
     * Cleanup when manager is no longer needed.
     */
    @Synchronized
    fun cleanup() {
        stop()
        if (isInitialized) {
            try {
                IKEv2NativeBridge.deinitializeCharon()
                isInitialized = false
                LogUtil.i(TAG, "Charon daemon deinitialized")
            } catch (e: Exception) {
                LogUtil.e(TAG, "Error deinitializing charon", e)
            }
        }
    }
}
