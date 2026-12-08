package fi.vladi.tarkastussite

import org.junit.Assert.*
import org.junit.Test

class DeveloperPremiumTest {
    private val tester=AccountStatus(true,true,"vlad.vastsenko@gmail.com","uid-a",true,true)

    @Test fun onlyExplicitDeveloperBuildAndVerifiedGoogleIdentity(){
        var persisted:String?=null
        val selection=DeveloperPremium.Selection({persisted},{persisted=it;true})
        assertTrue(selection.premium(true,tester))
        assertTrue(DeveloperPremium.eligible(true,tester.copy(email=tester.email!!.uppercase())))
        assertFalse(selection.premium(false,tester))
        assertFalse(selection.select(false,tester,true))
        for(status in listOf(AccountStatus(true),tester.copy(verified=false),tester.copy(google=false),
            tester.copy(email="other@example.org"),tester.copy(uid=null),tester.copy(signedIn=false),tester.copy(available=false))){
            assertFalse(DeveloperPremium.eligible(true,status))
            assertFalse(selection.select(true,status,true))
            assertFalse(selection.premium(true,status))
            assertFalse(selection.free(true,status))
        }
        assertNull(persisted)
    }

    @Test fun freeSelectionSurvivesFreshSessionAndStaysUidBound(){
        var persisted:String?=null
        fun newSession()=DeveloperPremium.Selection({persisted},{persisted=it;true})
        assertTrue(newSession().select(true,tester,true))
        val relaunched=newSession()
        assertTrue(relaunched.free(true,tester))
        assertFalse(relaunched.premium(true,tester))
        assertFalse(relaunched.free(false,tester))
        assertFalse(relaunched.free(true,tester.copy(uid="uid-b")))
        assertTrue(relaunched.premium(true,tester.copy(uid="uid-b")))
        assertTrue(relaunched.select(true,tester,false))
        assertTrue(newSession().premium(true,tester))
        newSession().select(true,tester,true)
        newSession().reset()
        assertTrue(newSession().premium(true,tester))
    }

    @Test fun explicitlySelectedFreeCannotInheritOfflineEntitlement(){
        assertFalse(siteOfflineEntitled(developerFree=true,premium=false,guestTrial=true))
        assertFalse(siteOfflineEntitled(developerFree=true,premium=true,guestTrial=true))
        assertTrue(siteOfflineEntitled(developerFree=false,premium=false,guestTrial=true))
        assertTrue(siteOfflineEntitled(developerFree=false,premium=true,guestTrial=false))
        assertFalse(siteOfflineEntitled(developerFree=false,premium=false,guestTrial=false))
    }
}
