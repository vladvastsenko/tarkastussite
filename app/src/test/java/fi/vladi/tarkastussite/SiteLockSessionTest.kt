package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class SiteLockSessionTest {
    @Test fun gateIsOptionalAndOnlyExplicitAuthenticationOpensTheCurrentInstance() {
        val session = SiteLockSession()
        assertFalse(session.locked(false))
        assertTrue(session.locked(true))
        assertTrue(session.locked(true))
        session.authenticated()
        assertFalse(session.locked(true))
        assertTrue(SiteLockSession().locked(true))
    }

    @Test fun russianAndFinnishLabelsWorkIndependentlyOfSystemLanguage() {
        assertEquals("Биометрическая защита", SiteBiometricLabels.get("ru").title)
        assertNotEquals(SiteBiometricLabels.get("en").title, SiteBiometricLabels.get("fi").title)
        assertEquals(SiteBiometricLabels.get("nb"), SiteBiometricLabels.get("no"))
    }
}
