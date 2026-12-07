"use strict";

const {createHash}=require("node:crypto");
const TRIAL_MS=7*24*60*60*1000;
const LIVE_MS=5*60*1000;
const COLLECTION="siteTrialEntitlements";
const key=uid=>createHash("sha256").update("tarkastus-site:trial:"+uid).digest("hex");

class TrialError extends Error {
  constructor(code,message) { super(message); this.code=code; }
}
const invalid=()=>new TrialError("invalid-argument","Invalid trial request.");

function decode(data) {
  if (!data || typeof data!=="object" || Array.isArray(data) ||
      !["start","status"].includes(data.trialAction) ||
      Object.keys(data).some(k=>!["trialAction","localTrialEndsAt"].includes(k)))
    throw invalid();
  const cap=data.localTrialEndsAt;
  if (cap!==undefined && (!Number.isSafeInteger(cap) || cap<=0 || data.trialAction!=="start"))
    throw invalid();
  return {action:data.trialAction,cap};
}
function receipt(uid,now,record) {
  const end=record?.end??0, started=record?.started;
  if (record && (!Number.isSafeInteger(started) || !Number.isSafeInteger(end) ||
      started<=0 || started>now || end<=started || end-started>TRIAL_MS))
    throw new TrialError("internal","Invalid stored trial.");
  const eligible=end>now;
  return {uid,source:"trial",state:"TRIAL",eligible,verifiedAt:now,
    offlineExpiresAt:end,expiresAt:eligible ? Math.min(end,now+LIVE_MS) : 0};
}
async function owner(auth,uid) {
  let user;
  try { user=await auth.getUser(uid); }
  catch (e) {
    if (e?.code==="auth/user-not-found") {
      const missing=new TrialError("permission-denied","Verified account required.");
      missing.deletedAccount=true;
      throw missing;
    }
    throw e;
  }
  if (user?.uid!==uid || user.disabled || user.emailVerified!==true)
    throw new TrialError("permission-denied","Verified account required.");
}
function createService({auth,db,now=Date.now}) {
  const reference=uid=>db.collection(COLLECTION).doc(key(uid));
  async function handle(request) {
    const uid=request.auth?.uid;
    if (typeof uid!=="string" || !uid || uid.length>128)
      throw new TrialError("unauthenticated","Sign in required.");
    // The exported SDK handler verifies the App Check token. Never trust body fields.
    if (!request.app?.appId) throw new TrialError("unauthenticated","App verification required.");
    const {action,cap}=decode(request.data);
    await owner(auth,uid);
    const ref=reference(uid);
    if (action==="status") {
      const current=await ref.get();
      return receipt(uid,now(),current.exists ? current.data() : null);
    }
    const result=await db.runTransaction(async tx=>{
      const current=await tx.get(ref), currentTime=now();
      if (current.exists) return receipt(uid,currentTime,current.data());
      const end=Math.min(currentTime+TRIAL_MS,cap??Infinity);
      if (end<=currentTime) throw invalid();
      const record={started:currentTime,end};
      tx.create(ref,record);
      return receipt(uid,currentTime,record);
    });
    try { await owner(auth,uid); }
    catch (e) {
      // Covers an account deleted just before transaction commit, even if its trigger ran first.
      if (e instanceof TrialError && e.deletedAccount===true) await ref.delete();
      throw e;
    }
    return result;
  }
  async function deleteAccount(uid) { await reference(uid).delete(); }
  return {handle,deleteAccount};
}
module.exports={TRIAL_MS,LIVE_MS,COLLECTION,TrialError,createService,key};
