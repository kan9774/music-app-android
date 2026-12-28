package com.kan9774.musicapp

import com.kan9774.musicapp.api.AccessClaimResult
import com.kan9774.musicapp.api.AccessErrorKind
import com.kan9774.musicapp.api.AccessErrors
import com.kan9774.musicapp.api.AccessPollOutcome
import com.kan9774.musicapp.api.AccessStates
import com.kan9774.musicapp.api.ApiParser
import com.kan9774.musicapp.data.PendingAccess
import com.kan9774.musicapp.data.PendingAccessCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class AccessStatesTest {
    private fun claim(
        status: String,
        token: String? = null,
        alreadyClaimed: Boolean = false
    ) = AccessClaimResult(
        status = status,
        requestId = "req-1",
        alreadyClaimed = alreadyClaimed,
        token = token,
        deviceId = null,
        deviceName = "Celular",
        profileName = "Ana",
        profileRole = "member"
    )

    @Test
    fun pendingRejectedAlreadyClaimedAndApprovedStates() {
        assertEquals(AccessPollOutcome.Pending, AccessStates.fromClaim(claim("pending")))
        assertEquals(AccessPollOutcome.Rejected, AccessStates.fromClaim(claim("rejected")))
        assertEquals(AccessPollOutcome.Rejected, AccessStates.fromClaim(claim("revoked")))
        assertEquals(
            AccessPollOutcome.AlreadyClaimed,
            AccessStates.fromClaim(claim("approved", alreadyClaimed = true))
        )
        assertEquals(
            AccessPollOutcome.AlreadyClaimed,
            AccessStates.fromClaim(claim("approved", token = null))
        )
        val approved = AccessStates.fromClaim(claim("approved", token = "tok-1"))
        assertTrue(approved is AccessPollOutcome.Approved)
        approved as AccessPollOutcome.Approved
        assertEquals("tok-1", approved.token)
        assertEquals("Ana", approved.profileName)
        assertEquals("Celular", approved.deviceName)
    }

    @Test
    fun claimParserReadsEveryStatusVariant() {
        val approved = ApiParser.parseAccessClaim(
            """{"status":"approved","request_id":"r","token":"t","device_id":3,
                "device_name":"Moto","profile":{"id":2,"name":"Ana","role":"member"}}"""
        )
        assertEquals("approved", approved.status)
        assertEquals("t", approved.token)
        assertEquals(3, approved.deviceId)
        assertEquals("Ana", approved.profileName)

        val already = ApiParser.parseAccessClaim(
            """{"status":"approved","request_id":"r","already_claimed":true}"""
        )
        assertTrue(already.alreadyClaimed)
        assertNull(already.token)

        val rejected = ApiParser.parseAccessClaim("""{"status":"rejected","request_id":"r"}""")
        assertEquals("rejected", rejected.status)
    }

    @Test
    fun errorMappingDistinguishesInvalidInvitationAndNetwork() {
        val invalid = AccessErrors.map(403, "invalid_invitation", null)
        assertEquals(AccessErrorKind.INVALID_INVITATION, invalid.kind)
        val invalidClaim = AccessErrors.map(403, "invalid_claim", null)
        assertEquals(AccessErrorKind.INVALID_CLAIM, invalidClaim.kind)
        assertEquals(AccessErrorKind.VALIDATION, AccessErrors.map(400, "validation_error", "Falta nombre").kind)
        assertEquals(AccessErrorKind.UNREACHABLE, AccessErrors.network(java.io.IOException("x")).kind)
        assertEquals(AccessErrorKind.TIMEOUT, AccessErrors.network(SocketTimeoutException()).kind)
        assertTrue(AccessErrors.messageFor(AccessErrorKind.UNREACHABLE, null).contains("No se pudo conectar"))
    }

    @Test
    fun pendingAccessRoundTripsAndRejectsInvalidData() {
        val pending = PendingAccess(
            host = "192.168.1.20",
            port = 8787,
            requestId = "req-abc",
            claimToken = "claim-secret",
            deviceName = "Celular de Ana",
            invitation = "inv-1"
        )
        assertEquals(pending, PendingAccessCodec.decode(PendingAccessCodec.encode(pending)))
        assertNull(PendingAccessCodec.decode(null))
        assertNull(PendingAccessCodec.decode("no es json"))
        assertNull(
            PendingAccessCodec.decode(
                """{"host":"192.168.1.20","port":8787,"request_id":"","claim_token":"x"}"""
            )
        )
        assertNull(
            PendingAccessCodec.decode(
                """{"host":"192.168.1.20","port":8787,"request_id":"r","claim_token":""}"""
            )
        )
    }

    @Test
    fun profileMeParserReadsProfileAndDevice() {
        val me = ApiParser.parseProfileMe(
            """{"profile":{"id":2,"name":"Ana","role":"member","is_admin":false},
                "device":{"id":5,"name":"Celular"},"legacy_token":false}"""
        )
        assertEquals("Ana", me.profileName)
        assertEquals("Celular", me.deviceName)
        assertEquals(2, me.profileId)
        assertTrue(!me.isAdmin)
    }
}
