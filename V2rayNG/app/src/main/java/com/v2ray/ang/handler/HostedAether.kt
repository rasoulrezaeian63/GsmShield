package com.v2ray.ang.handler

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.Strictness
import com.v2ray.ang.core.AetherCore
import com.v2ray.ang.core.IKEv2Manager
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.util.LogUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID

object HostedAether {
    private const val KEY = "hosted_aether_v1"
    private const val PREFIX = "hosted-aether:"
    private val client = OkHttpClient.Builder().followRedirects(false).build()
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).create()
    private val lock = Mutex()
    private val revision = MutableStateFlow(0L)
    val updates = revision.asStateFlow()

    data class Entry(val profile: ProfileItem, val raw: String)

    fun owns(guid: String) = guid.startsWith(PREFIX)

    internal fun parse(body: String): Map<String, Entry> {
        val text = body.removePrefix("\uFEFF").trim()
        require(text.isNotEmpty())
        val elements = gson.fromJson(if (text.startsWith("[")) text else "[$text]", JsonArray::class.java)
        val entries = linkedMapOf<String, Entry>()
        for (element in elements) {
            val config = element.asJsonObject
            val name = config.get("remarks")?.asString?.trim().orEmpty()
            require(name.isNotBlank())
            val command = config.get("aetherCommand")?.asString.orEmpty()
            require(command.startsWith("aether "))
            val core = requireNotNull(AetherCore.ofCommand(command, 10819))
            require(config.getAsJsonArray("outbounds").any { outbound ->
                val item = outbound.asJsonObject
                val settings = item.getAsJsonObject("settings")
                item.get("protocol")?.asString == "socks" && settings != null &&
                    (settings.getAsJsonArray("servers")?.any { it.asJsonObject.get("port")?.asInt == core.port } == true ||
                        settings.get("port")?.asInt == core.port)
            })
            val id = config.get("id")?.asString?.trim().orEmpty().ifBlank { name }
            val guid = PREFIX + UUID.nameUUIDFromBytes(id.toByteArray())
            require(guid !in entries)
            val profile = ProfileItem.create(EConfigType.CUSTOM).apply { remarks = name }
            entries[guid] = Entry(profile, config.toString())
        }
        return entries
    }

    fun candidates(): Map<String, Entry> {
        if (PhonixPolicy.allowedSubs().none { it.subscription.enabled }) return emptyMap()
        val raw = MmkvManager.decodeSettingsString(KEY) ?: return emptyMap()
        return try {
            parse(raw)
        } catch (error: Exception) {
            LogUtil.e("HostedAether", "Read stored profiles", IllegalArgumentException(error.javaClass.simpleName))
            emptyMap()
        }
    }

    suspend fun refresh() = lock.withLock {
        try {
            if (PhonixPolicy.allowedSubs().none { it.subscription.enabled }) return@withLock
            val request = Request.Builder().url("https://netlixy.ir/aether.json").header("Cache-Control", "no-cache").build()
            val body = requireNotNull(IKEv2Manager.awaitResponseBody(client.newCall(request)))
            parse(body)
            currentCoroutineContext().ensureActive()
            check(MmkvManager.encodeSettings(KEY, body))
            revision.value++
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LogUtil.e("HostedAether", "Refresh profiles", IllegalArgumentException(error.javaClass.simpleName))
        }
    }
}
