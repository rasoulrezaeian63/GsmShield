package com.v2ray.ang.handler

import com.v2ray.ang.enums.EConfigType
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HostedAetherTest {
    private val first = """{"remarks":"Hyper Sonic Danmark","aetherCommand":"aether --bind 127.0.0.1:10820 --psiphon --psiphon-bind 127.0.0.1:10819 --psiphon-region DK","outbounds":[{"protocol":"socks","settings":{"address":"127.0.0.1","port":10819}}],"routing":{"rules":[]}}"""
    private val second = first.replace("Hyper Sonic Danmark", "Irancell").replace(" DK", " CA")

    @Test fun readsCommaSeparatedExportsAndReplacesList() {
        val profiles = HostedAether.parse("$first,\n$second")
        assertEquals(listOf("Hyper Sonic Danmark", "Irancell"), profiles.values.map { it.profile.remarks })
        assertEquals(EConfigType.CUSTOM, profiles.values.first().profile.configType)
        assertTrue(profiles.values.first().raw.contains("routing"))
        assertEquals(profiles.keys.last(), HostedAether.parse("[$second]").keys.single())
        assertEquals(profiles.keys.first(), HostedAether.parse(first).keys.single())
        assertTrue(HostedAether.parse("[]").isEmpty())
    }

    @Test fun rejectsIncompleteOrMismatchedExports() {
        for (bad in listOf("", "$first,{}", "$first,$first", first.replace(":10819}", ":10999}"))) {
            assertThrows(Exception::class.java) { HostedAether.parse(bad) }
        }
    }
}
