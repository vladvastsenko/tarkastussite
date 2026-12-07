"use strict";

const {initializeApp}=require("firebase-admin/app");
const {getAuth}=require("firebase-admin/auth");
const {getFirestore}=require("firebase-admin/firestore");
const {onCall,HttpsError}=require("firebase-functions/v2/https");
const functionsV1=require("firebase-functions/v1");
const {createService,TrialError}=require("./trial");
initializeApp();
const service=createService({auth:getAuth(),db:getFirestore()});

exports.verifySiteTrial=onCall({region:"europe-west1",maxInstances:3,enforceAppCheck:true},async request=>{
  try { return await service.handle(request); }
  catch (error) {
    if (error instanceof TrialError) throw new HttpsError(error.code,error.message);
    // Do not echo backend errors or identifiers to the app.
    throw new HttpsError("internal","Could not check the trial.");
  }
});

// Firebase Auth account-deletion events require first-generation functions.
exports.cleanupDeletedSiteTrial=functionsV1.region("europe-west1")
  .runWith({failurePolicy:true,maxInstances:2}).auth.user().onDelete(user=>service.deleteAccount(user.uid));
