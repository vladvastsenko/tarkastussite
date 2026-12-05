package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class DeveloperPremiumTest {
    private val tester=AccountStatus(true,true,"vlad.vastsenko@gmail.com","uid-a",true,true)
    @Test fun onlyExplicitDeveloperBuildAndVerifiedGoogleIdentity(){
        DeveloperPremium.reset()
        assertTrue(DeveloperPremium.premium(true,tester))
        assertTrue(DeveloperPremium.eligible(true,tester.copy(email=tester.email!!.uppercase())))
        assertFalse(DeveloperPremium.premium(false,tester))
        for(status in listOf(AccountStatus(true),tester.copy(verified=false),tester.copy(google=false),
            tester.copy(email="other@example.org"),tester.copy(uid=null),tester.copy(signedIn=false),tester.copy(available=false))){
            assertFalse(DeveloperPremium.eligible(true,status))
            assertFalse(DeveloperPremium.select(true,status,false))
            assertFalse(DeveloperPremium.workspaceAllowed(true,status))
            assertTrue(DeveloperPremium.workspaceAllowed(false,status))
        }
    }
    @Test fun switchIsUidBoundAndResettable(){
        DeveloperPremium.reset()
        try{
            assertTrue(DeveloperPremium.select(true,tester,true))
            assertFalse(DeveloperPremium.premium(true,tester))
            assertTrue(DeveloperPremium.workspaceAllowed(false,tester))
            assertTrue(DeveloperPremium.premium(true,tester.copy(uid="uid-b")))
            assertTrue(DeveloperPremium.select(true,tester,false))
            assertTrue(DeveloperPremium.premium(true,tester))
            DeveloperPremium.select(true,tester,true)
            DeveloperPremium.reset()
            assertTrue(DeveloperPremium.premium(true,tester))
        }finally{DeveloperPremium.reset()}
    }
}
