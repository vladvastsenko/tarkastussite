"use strict";

const assert=require("node:assert/strict");
const test=require("node:test");
const {setTimeout:sleep}=require("node:timers/promises");
const {initializeApp,deleteApp}=require("firebase-admin/app");
const {getAuth}=require("firebase-admin/auth");
const {getFirestore}=require("firebase-admin/firestore");
const {createService,COLLECTION,key,TRIAL_MS}=require("./trial");

const project="demo-tarkastus-site-trial";
const authHost="127.0.0.1:9099";
const firestoreHost="127.0.0.1:8080";
const functionsHost="127.0.0.1:5001";

// Hard fail instead of making any production call if the runner is misconfigured.
assert.equal(process.env.GCLOUD_PROJECT,project);
assert.equal(process.env.FIREBASE_AUTH_EMULATOR_HOST,authHost);
assert.equal(process.env.FIRESTORE_EMULATOR_HOST,firestoreHost);
const app=initializeApp({projectId:project});
const auth=getAuth(app);
const db=getFirestore(app);
const password="site-demo-only-not-a-real-credential";
const users={
  alice:{uid:"site-emu-alice",email:"alice@example.invalid",password,emailVerified:true},
  bob:{uid:"site-emu-bob",email:"bob@example.invalid",password,emailVerified:true},
  unverified:{uid:"site-emu-unverified",email:"unverified@example.invalid",password,emailVerified:false},
};
const input=(uid,action="status",options={})=>({auth:{uid},app:{appId:"mock-attested-metadata"},data:{trialAction:action,...options}});

async function fresh(user) {
  await auth.deleteUser(user.uid).catch(error=>{if(error.code!=="auth/user-not-found")throw error;});
  await db.collection(COLLECTION).doc(key(user.uid)).delete();
  await auth.createUser(user);
}
async function authToken(user) {
  const response=await fetch("http://"+authHost+"/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-api-key",{
    method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({email:user.email,password,returnSecureToken:true}),
  });
  assert.equal(response.status,200);
  const {idToken}=await response.json();
  assert.equal(typeof idToken,"string");
  return idToken;
}
async function callNoAppCheck(token) {
  const response=await fetch("http://"+functionsHost+"/"+project+"/europe-west1/verifySiteTrial",{
    method:"POST",headers:{"Content-Type":"application/json",...(token?{Authorization:"Bearer "+token}:{})},
    body:JSON.stringify({data:{trialAction:"status"}}),
  });
  const result=await response.json();
  assert.equal(response.status,401,JSON.stringify(result));
  assert.equal(result.error.status,"UNAUTHENTICATED");
}

test("Site backend: emulated Auth and Firestore, callable wire and account deletion",async t=>{
  t.after(()=>deleteApp(app));
  for (const user of Object.values(users)) await fresh(user);
  let clock=Date.now();
  const service=createService({db,auth,now:()=>clock});
  const uid=users.alice.uid; const aliceRef=db.collection(COLLECTION).doc(key(uid));
  const token=await authToken(users.alice);
  await callNoAppCheck();
  await callNoAppCheck(token);
  const firestoreUrl="http://"+firestoreHost+"/v1/projects/"+project+"/databases/(default)/documents";
  const requestHeaders={Authorization:"Bearer "+token,"Content-Type":"application/json"};
  const clientWrite=await fetch(firestoreUrl+"/"+COLLECTION+"?documentId="+key(uid),{
    method:"POST",headers:requestHeaders,body:JSON.stringify({fields:{started:{integerValue:String(clock)},end:{integerValue:String(clock+TRIAL_MS)}}}),
  });
  assert.equal(clientWrite.status,403,await clientWrite.text());
  assert.equal((await service.handle(input(uid))).eligible,false);
  await assert.rejects(service.handle(input(users.unverified.uid,"start")),e=>e.code==="permission-denied");
  // Positive attestation itself cannot be issued by the emulators; the injected app
  // metadata below only exercises app policy after evidence has been verified by the SDK.
  const cap=clock+600000;
  const [a,b]=await Promise.all([service.handle(input(uid,"start",{localTrialEndsAt:cap})),
    service.handle(input(uid,"start",{localTrialEndsAt:cap}))]);
  assert.equal(a.offlineExpiresAt,cap);
  assert.deepEqual(a,b);
  assert.equal((await aliceRef.get()).data().end,cap);
  const clientRead=await fetch(firestoreUrl+"/"+COLLECTION+"/"+key(uid),{headers:requestHeaders});
  assert.equal(clientRead.status,403,await clientRead.text());
  assert.equal((await service.handle(input(users.bob.uid))).eligible,false);
  clock=cap;
  assert.equal((await service.handle(input(uid))).eligible,false);
  assert.equal((await service.handle(input(uid,"start"))).offlineExpiresAt,cap);
  await auth.deleteUser(uid);
  for (let attempt=0;attempt<30 && (await aliceRef.get()).exists;attempt++) await sleep(500);
  assert.equal((await aliceRef.get()).exists,false,"Auth deletion trigger failed to remove trial");
  await assert.rejects(service.handle(input(uid)),e=>e.code==="permission-denied");
});
