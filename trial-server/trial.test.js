"use strict";

const assert=require("node:assert/strict");
const test=require("node:test");
const {createService,TRIAL_MS,LIVE_MS,COLLECTION,key}=require("./trial");

function fixture() {
  let clock=1800000000000, queue=Promise.resolve();
  const accounts=new Map([["alice",{uid:"alice",emailVerified:true}],["bob",{uid:"bob",emailVerified:true}]]);
  const records=new Map();
  const auth={async getUser(uid) {
    if (!accounts.has(uid)) throw Object.assign(new Error("not found"),{code:"auth/user-not-found"});
    return accounts.get(uid);
  }};
  const db={
    collection(name) {
      assert.equal(name,COLLECTION);
      return {doc(id) { return {id,async get(){
        return {exists:records.has(id),data:()=>records.get(id)};
      },async delete(){records.delete(id);}}; }};
    },
    runTransaction(work) {
      const current=queue.then(()=>work({
        get:ref=>ref.get(),
        create:(ref,data)=>{
          assert(!records.has(ref.id),"grant overwritten");
          records.set(ref.id,data);
        },
      }));
      queue=current.catch(()=>{});
      return current;
    },
  };
  const service=createService({auth,db,now:()=>clock});
  const req=(action="status",uid="alice",data={})=>({auth:{uid},app:{appId:"site"},data:{trialAction:action,...data}});
  return {service,accounts,records,req,now:()=>clock,advance:ms=>{clock+=ms;},db};
}
const errorCode=code=>error=>error.code===code;

test("denies missing Auth or App Check and never enrolls",async()=>{
  const {service,req,records}=fixture();
  await assert.rejects(service.handle({...req("start"),auth:undefined}),errorCode("unauthenticated"));
  await assert.rejects(service.handle({...req("start"),app:undefined}),errorCode("unauthenticated"));
  assert.equal(records.size,0);
});
test("rejects disabled, missing, or unverified Firebase accounts",async()=>{
  const {service,req,accounts,records}=fixture();
  accounts.set("disabled",{uid:"disabled",emailVerified:true,disabled:true});
  accounts.set("unverified",{uid:"unverified",emailVerified:false});
  for (const uid of ["disabled","unverified","missing"]) {
    await assert.rejects(service.handle(req("start",uid)),errorCode("permission-denied"));
    await assert.rejects(service.handle(req("status",uid)),errorCode("permission-denied"));
  }
  assert.equal(records.size,0);
});
test("rejects unknown actions, forged UID, purchase token and invalid cap",async()=>{
  const {service,req,records}=fixture();
  for (const request of [req("grant"),req("start","alice",{uid:"bob"}),
    req("start","alice",{purchaseToken:"sample"}),req("start","alice",{localTrialEndsAt:0}),
    req("status","alice",{localTrialEndsAt:1800000000001})])
    await assert.rejects(service.handle(request),errorCode("invalid-argument"));
  assert.equal(records.size,0);
});
test("status is read-only and has no lease before enrollment",async()=>{
  const {service,req,records}=fixture();
  const proof=await service.handle(req());
  assert.equal(proof.eligible,false);
  assert.equal(proof.uid,"alice");
  assert.equal(proof.expiresAt,0);
  assert.equal(records.size,0);
});
test("returns the Site client contract and limits online lease independently",async()=>{
  const {service,req,now,advance}=fixture();
  const started=now();
  assert.deepEqual(await service.handle(req("start")),{
    uid:"alice",source:"trial",state:"TRIAL",eligible:true,verifiedAt:started,
    offlineExpiresAt:started+TRIAL_MS,expiresAt:started+LIVE_MS,
  });
  advance(LIVE_MS+1);
  const proof=await service.handle(req());
  assert.equal(proof.offlineExpiresAt,started+TRIAL_MS);
  assert.equal(proof.expiresAt,now()+LIVE_MS);
});
test("does not prolong an already-started local trial",async()=>{
  const {service,req,now}=fixture();
  const cap=now()+60000;
  await assert.rejects(service.handle(req("start","alice",{localTrialEndsAt:now()-1})),errorCode("invalid-argument"));
  const proof=await service.handle(req("start","alice",{localTrialEndsAt:cap}));
  assert.equal(proof.offlineExpiresAt,cap);
  assert.equal(proof.expiresAt,cap);
});
test("persisted transaction is idempotent and UID-bound under repeated starts",async()=>{
  const {service,req,records,advance,now}=fixture();
  const cap=now()+250000;
  const [first,again]=await Promise.all([
    service.handle(req("start","alice",{localTrialEndsAt:cap})),service.handle(req("start")),
  ]);
  assert.equal(first.offlineExpiresAt,cap);
  assert.equal(again.offlineExpiresAt,cap);
  assert.equal(records.size,1);
  advance(1000);
  assert.equal((await service.handle(req("start"))).offlineExpiresAt,cap);
  assert.equal((await service.handle(req("status","bob"))).eligible,false);
});
test("expiry cannot re-start the same UID",async()=>{
  const {service,req,advance}=fixture();
  const first=await service.handle(req("start"));
  advance(TRIAL_MS);
  assert.equal((await service.handle(req())).eligible,false);
  const later=await service.handle(req("start"));
  assert.equal(later.eligible,false);
  assert.equal(later.offlineExpiresAt,first.offlineExpiresAt);
});
test("deletion removes only that account's trial record",async()=>{
  const {service,req,records,accounts}=fixture();
  await service.handle(req("start"));
  await service.handle(req("start","bob"));
  accounts.delete("alice");
  await service.deleteAccount("alice");
  assert(!records.has(key("alice")));
  assert(records.has(key("bob")));
  await assert.rejects(service.handle(req()),errorCode("permission-denied"));
});
test("start detects an account retired before transaction finished",async()=>{
  const {service,req,db,accounts,records}=fixture();
  const run=db.runTransaction;
  db.runTransaction=async work=>{const proof=await run(work); accounts.delete("alice");return proof;};
  await assert.rejects(service.handle(req("start")),errorCode("permission-denied"));
  assert.equal(records.size,0);
});
test("corrupt stored deadlines fail closed",async()=>{
  const {service,req,records,now}=fixture();
  records.set(key("alice"),{started:now(),end:now()+TRIAL_MS+1});
  await assert.rejects(service.handle(req()),errorCode("internal"));
});

test("temporary disabled status cannot erase an activated deadline",async()=>{
  const {service,req,db,accounts,records,advance}=fixture();
  const run=db.runTransaction;
  db.runTransaction=async work=>{const proof=await run(work); accounts.get("alice").disabled=true;return proof;};
  await assert.rejects(service.handle(req("start")),errorCode("permission-denied"));
  const original=records.get(key("alice")).end;
  advance(1000);
  accounts.get("alice").disabled=false;
  db.runTransaction=run;
  assert.equal((await service.handle(req("start"))).offlineExpiresAt,original);
});
