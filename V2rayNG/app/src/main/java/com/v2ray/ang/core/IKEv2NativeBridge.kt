package com.v2ray.ang.core

import android.content.Context
import android.os.ParcelFileDescriptor
import com.v2ray.ang.util.LogUtil

/**
 * Native bridge to strongSwan IKEv2 libraries.
 * 
 * This class provides JNI bindings to the strongSwan charon daemon
 * for establishing IKEv2/IPsec VPN connections.
 */
object IKEv2NativeBridge {
    private const val TAG = "IKEv2Native"
    
    init {
        try {
            // Load our native bridge (it will load strongSwan libs dynamically)
            System.loadLibrary("ikev2native")
            LogUtil.i(TAG, "IKEv2 native bridge loaded successfully")
        } catch (e: UnsatisfiedLinkError) {
            LogUtil.e(TAG, "Failed to load IKEv2 native bridge", e)
        }
    }
    
    /**
     * Initialize the charon daemon.
     * @param appDir Application data directory
     * @param logFile Log file path
     * @return true if initialized successfully
     */
    external fun initializeCharon(appDir: String, logFile: String): Boolean
    
    /**
     * Deinitialize and cleanup the charon daemon.
     */
    external fun deinitializeCharon()
    
    /**
     * Start an IKEv2 connection.
     * @param server Server address
     * @param username Username for EAP authentication
     * @param password Password for EAP authentication
     * @param tunFd File descriptor for the VPN tunnel interface
     * @return true if connection initiated successfully
     */
    external fun initiateConnection(
        server: String,
        username: String,
        password: String,
        tunFd: Int
    ): Boolean
    
    /**
     * Terminate the active IKEv2 connection.
     */
    external fun terminateConnection()
    
    /**
     * Get the current connection state.
     * @return State string (CONNECTING, CONNECTED, DISCONNECTED, etc.)
     */
    external fun getConnectionState(): String
    
    /**
     * Check if native libraries are available.
     */
    fun isAvailable(): Boolean {
        return try {
            // Try to call a native method to verify libraries loaded correctly
            getConnectionState()
            true
        } catch (e: UnsatisfiedLinkError) {
            false
        } catch (e: Exception) {
            // If we get any other exception, it means the native code is there
            // but maybe not initialized - still counts as available
            true
        }
    }
}
