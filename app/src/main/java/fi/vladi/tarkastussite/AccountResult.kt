package fi.vladi.tarkastussite

internal enum class AccountResult { SUCCESS, CANCELLED, FAILED, RECENT_LOGIN_REQUIRED }
internal data class AccountStatus(val available:Boolean,val signedIn:Boolean=false,val email:String?=null,val uid:String?=null,val verified:Boolean=false,val google:Boolean=false)
