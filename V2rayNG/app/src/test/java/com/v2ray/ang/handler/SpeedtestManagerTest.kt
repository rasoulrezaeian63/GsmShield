package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SpeedtestManagerTest {
    @Test fun readsReplyWithoutOpeningTcp() {
        for ((reply, expected) in listOf("time=45.3 ms" to 45L, "time<1 ms" to 1L, "time=0,2 ms" to 1L)) {
            assertEquals(expected, SpeedtestManager.pingDelay("icmp_seq=1 ttl=56 $reply") { error("unexpected TCP") })
        }
    }

    @Test fun packetLossUsesTcpAndPreservesFailure() {
        assertEquals(123L, SpeedtestManager.pingDelay("100% packet loss, time 0ms") { 123L })
        assertEquals(-1L, SpeedtestManager.pingDelay("") { -1L })
    }
}
