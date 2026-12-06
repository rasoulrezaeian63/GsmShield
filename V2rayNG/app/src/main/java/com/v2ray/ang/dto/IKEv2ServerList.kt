package com.v2ray.ang.dto

import com.google.gson.annotations.SerializedName

/**
 * Data structure for IKEv2 server list fetched from remote URL.
 */
data class IKEv2ServerList(
    @SerializedName("username")
    val username: String,
    
    @SerializedName("password")
    val password: String,
    
    @SerializedName("servers")
    val servers: List<IKEv2Server>
)

data class IKEv2Server(
    @SerializedName("name")
    val name: String,
    
    @SerializedName("address")
    val address: String,
    
    @SerializedName("id")
    val id: String? = null
)
