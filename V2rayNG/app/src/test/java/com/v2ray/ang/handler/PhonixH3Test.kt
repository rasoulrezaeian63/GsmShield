package com.v2ray.ang.handler

import com.v2ray.ang.core.AetherCore
import com.v2ray.ang.core.AetherExit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PhonixH3Test {
    @Test fun standaloneRegionsRequireSubscriptionAndHaveNoExit() {
        assertTrue(PhonixPolicy.directH3Profiles(false).isEmpty())
        val profiles = PhonixPolicy.directH3Profiles(true)
        assertEquals(5, profiles.size)
        for (region in listOf("DE", "US", "NL", "FR", "FI")) {
            val profile = profiles.getValue("phonix-h3:$region")
            assertEquals("Hyper Sonic $region", profile.remarks)
            val core = AetherCore.of(profile, 1819)
            assertTrue(core.arguments.windowed(2).contains(listOf("--psiphon-server-entries", "shipped-list")))
            assertEquals(AetherExit.PLAIN, core.exit)
            assertTrue(core.arguments.containsAll(listOf("--masque", "--h3", "--handshake-via", region, "--masque-sni", "grok.com,chatgpt.com")))
        }
    }
}
