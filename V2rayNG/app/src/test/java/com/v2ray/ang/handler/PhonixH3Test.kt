package com.v2ray.ang.handler

import com.v2ray.ang.core.AetherCore
import com.v2ray.ang.core.AetherExit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PhonixH3Test {
    @Test fun standaloneRegionsUseScannedH2AndRegionalPsiphon() {
        assertTrue(PhonixPolicy.directH3Profiles(false).isEmpty())
        val carrier = PhonixPolicy.directH3Profiles(true).values.first().apply {
            server = "192.0.2.1"
            serverPort = "443"
            aetherExitNode = "subscription"
        }
        val profiles = PhonixPolicy.directH3Profiles(true, carrier)
        assertEquals(5, profiles.size)
        for (region in listOf("DE", "US", "NL", "FR", "FI")) {
            val profile = profiles.getValue("phonix-h3:$region")
            assertEquals("Hyper Sonic $region", profile.remarks)
            val core = AetherCore.of(profile, 1819)
            assertTrue(core.arguments.windowed(2).contains(listOf("--psiphon-server-entries", "shipped-list")))
            assertEquals(AetherExit.PLAIN, core.exit)
            assertTrue(core.arguments.containsAll(listOf("--h2", "--psiphon", "--masque-sni", "grok.com,chatgpt.com")))
            assertTrue(listOf("--psiphon-region", region) in core.arguments.windowed(2))
            assertTrue(listOf("--peer", "192.0.2.1:443") in core.arguments.windowed(2))
            assertTrue(listOf("--psiphon-bind", "127.0.0.1:1819") in core.arguments.windowed(2))
            assertTrue("--handshake-via" !in core.arguments)
        }
    }
}
