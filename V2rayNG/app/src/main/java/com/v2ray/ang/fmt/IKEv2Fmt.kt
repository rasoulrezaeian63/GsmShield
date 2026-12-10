package com.v2ray.ang.fmt

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.idnHost
import com.v2ray.ang.util.HttpUtil
import com.v2ray.ang.util.Utils
import java.net.URI

/**
 * Formatter for IKEv2 protocol URIs.
 * 
 * Format: ikev2://[username:password@]server[:port][#remarks]
 * 
 * Example: ikev2://user:pass@vpn.example.com:500#MyVPN
 */
object IKEv2Fmt : FmtBase() {
    
    private const val DEFAULT_PORT = 500
    
    /**
     * Parses an IKEv2 URI string into a ProfileItem object.
     *
     * @param str the IKEv2 URI string to parse
     * @return the parsed ProfileItem object, or null if parsing fails
     */
    fun parse(str: String): ProfileItem? {
        val config = ProfileItem.create(EConfigType.IKEV2)

        try {
            // Support both ikev2:// and ikv:// schemes
            val normalizedStr = str.removePrefix("ikv://").removePrefix("ikev2://")
            val uri = URI(Utils.fixIllegalUrl("ikev2://$normalizedStr"))
            
            if (uri.idnHost.isEmpty()) return null

            config.server = uri.idnHost
            config.serverPort = if (uri.port > 0) uri.port.toString() else DEFAULT_PORT.toString()
            config.remarks = Utils.decodeURIComponent(uri.rawFragment.orEmpty()).let {
                it.ifEmpty { "IKEv2 ${config.server}" } 
            }

            // Parse username and password from userInfo
            if (uri.rawUserInfo?.isEmpty() == false) {
                val result = if (uri.rawUserInfo.contains(":")) {
                    uri.rawUserInfo.split(":", limit = 2).map(Utils::decodeURIComponent)
                } else if (uri.userInfo.contains(":")) {
                    uri.userInfo.split(":", limit = 2)
                } else {
                    Utils.decode(uri.userInfo).split(":", limit = 2)
                }
                if (result.isNotEmpty()) {
                    config.username = result.first()
                    if (result.size == 2) {
                        config.password = result.last()
                    }
                }
            }

            return config
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    /**
     * Converts a ProfileItem object to an IKEv2 URI string.
     *
     * @param config the ProfileItem object to convert
     * @return the converted URI string
     */
    fun toUri(config: ProfileItem): String {
        val username = config.username.orEmpty()
        val userInfo = if (username.isEmpty()) "" else {
            val password = config.password.orEmpty()
            "${Utils.encodeURIComponent(username)}:${Utils.encodeURIComponent(password)}@"
        }
        val server = Utils.getIpv6Address(HttpUtil.toIdnDomain(config.server.orEmpty()))
        return "$userInfo$server:${config.serverPort}#${Utils.encodeURIComponent(config.remarks)}"
    }
}
