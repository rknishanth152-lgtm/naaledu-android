package com.naaledu.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteQrHelperTest {

    @Test
    fun `buildQrPayload and parseInviteCode round-trip 6-digit code`() {
        val payload = InviteQrHelper.buildQrPayload("482913")
        assertEquals("naaledu://join?code=482913", payload)
        assertEquals("482913", InviteQrHelper.parseInviteCode(payload))
    }

    @Test
    fun `parseInviteCode handles spaced digits and rejects invalid inputs`() {
        assertEquals("123456", InviteQrHelper.parseInviteCode("123 456"))
        assertEquals("654321", InviteQrHelper.parseInviteCode("naaledu://join?code=654321&farm=x"))
        assertNull(InviteQrHelper.parseInviteCode("12345"))
        assertNull(InviteQrHelper.parseInviteCode("1234567"))
        assertNull(InviteQrHelper.parseInviteCode("abcdef"))
    }
}
