package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TransferDeviceTest {
    @Test fun restrictTransferToOnePanelSubscription() {
        val token = "test_1234567890.abc"
        val host = PhonixPolicy.SUB_DOMAIN
        assertEquals(token, PhonixPolicy.transferToken("https://$host/sub/$token/"))
        assertNull(PhonixPolicy.transferToken("https://$host.example/sub/$token"))
        assertNull(PhonixPolicy.transferToken("https://$host/sub/$token/info"))
        assertNull(PhonixPolicy.transferToken("http://$host/sub/$token"))
    }
}
