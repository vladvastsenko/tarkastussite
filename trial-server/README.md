# Site: independent trial verification (not deployed)

This source is isolated from Site’s existing purchase and registration callables. It exports
`verifySiteTrial` (callable v2, Europe West) and `cleanupDeletedSiteTrial` (Auth deletion v1).
It does not read or write Play, billing records, Google Drive, login credentials, user emails or construction data.

The callable requires a real Firebase Auth session and App Check for the Site app. It verifies
the user through the Admin SDK, then accepts `{trialAction:"status"}` or
`{trialAction:"start",localTrialEndsAt?: number}`. Firebase Auth supplies the UID; clients never
supply it. It returns an explicit UID-bound `trial` receipt as expected by `VerifiedSiteTrial`.
Firestore transactions ensure start is idempotent and status never enrolls. The account grant
is at most seven days, capped by the optional already-started local trial, and each online
lease lasts at most five minutes. The draft uses one grant per Firebase UID, not per email.
An account deletion triggers deletion of the hashed UID's record. Records need to retain the
expiry after the trial until deletion so a repeat request for the same UID cannot restart it.

## Test and release gates

1. Run `npm ci` and `npm test` with Node 22. CI uses in-memory Auth and Firestore stand-ins
   for authorization and transaction-policy tests; this is not a live-account or Drive test.
2. Before any authorized deployment, test against a separate Firebase demo project and verify
   the Auth/Firestore integration, App Check enforcement, races, and deletion. Keep
   `siteTrialEntitlements/{id}` inaccessible to all client SDKs in the actual project's
   Firestore rules, including any overlapping wildcard rules. Only the server Admin SDK must
   write or read it. Test that before any app flag is enabled; there is no deploy configuration here.
3. The Android client only invokes this callable with explicit `-PsiteFirebase=true
   -PsiteTrialServer=true`. The latter defaults off, can be compiled with
   `-PsitePremiumCheckout=false` and disables developer Premium in that test configuration.
   Opening the explicit Drive-trial flow uses verified Firebase Google sign-in for new trial
   accounts; existing verified accounts can activate without another sign-in. Paid sign-in
   paths remain intact. Configure the Site project’s Play Integrity App Check, signing
   certificates and OAuth before enabling the flag. Firebase's [Play Integrity provider guide](https://firebase.google.com/docs/app-check/android/play-integrity-provider)
   covers both Play and off-store distribution. Test against an expendable Drive folder
   and two consenting accounts after authorized deployment.
4. Production deployment, the Blaze tier, signed APKs, checkout, and real Google Drive are
   outside this draft. Existing guest trial offline behaviour is unchanged.
