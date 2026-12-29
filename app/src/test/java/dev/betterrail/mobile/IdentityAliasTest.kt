package dev.betterrail.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class IdentityAliasTest {
    @Test
    fun failedLegacyInvitationUsesNewKeyOnRetry() {
        assertEquals("betterrail-device-v3", identityAlias(create = true, storedVersion = 2))
    }

    @Test
    fun reconnectRetainsTheEnrolledCertificate() {
        assertEquals("betterrail-device-v2", identityAlias(create = false, storedVersion = 2))
        assertEquals("betterrail-device-v3", identityAlias(create = false, storedVersion = 3))
    }
}
