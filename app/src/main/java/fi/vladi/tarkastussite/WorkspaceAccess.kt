package fi.vladi.tarkastussite

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract

internal object WorkspaceAccess {
    const val SHARED_FOLDER_REQUEST=108
    const val PRIVATE_BACKUP_REQUEST=114
    const val GRANT=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun persisted(resolver:ContentResolver,uri:Uri):Boolean=runCatching {
        resolver.persistedUriPermissions.any{it.uri==uri && it.isReadPermission && it.isWritePermission}
    }.getOrDefault(false)

    private const val READ=Intent.FLAG_GRANT_READ_URI_PERMISSION
    private const val WRITE=Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun persistedForSharedRead(resolver:ContentResolver,uri:Uri):Boolean=runCatching {
        resolver.persistedUriPermissions.any{it.uri==uri && it.isReadPermission}
    }.getOrDefault(false)

    fun releaseShared(resolver:ContentResolver,uri:Uri,requested:Int){
        val permission=resolver.persistedUriPermissions.firstOrNull{it.uri==uri} ?: return
        val actual=(if(permission.isReadPermission) READ else 0) or (if(permission.isWritePermission) WRITE else 0)
        val flags=requested and actual
        if(flags!=0)resolver.releasePersistableUriPermission(uri,flags)
    }

    fun sharedPickerIntent():Intent=Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply{
        addFlags(READ or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
    }

    /** Store only the tree selected by Android. Remote checks belong to upload/browse,
     * not to handling the picker grant. The caller captures the Premium operation marker when launching. */
    fun acceptSharedPickerResult(
        resultCode:Int, data:Intent?, pickerAuthorization:String?, currentAuthorization:String?, previous:String?, privateTree:String?,
        acquire:(Uri,Int)->Unit, hasGrant:(Uri)->Boolean, save:(String,String)->Unit, release:(Uri,Int)->Unit,
    ):Boolean {
        if(resultCode!=Activity.RESULT_OK)return false
        val result=data ?: return false
        val tree=result.data ?: return false
        check(pickerAuthorization!=null && pickerAuthorization==currentAuthorization)
        val candidate=tree.toString()
        validateSharedTree(tree,privateTree)
        val alreadyGranted=hasGrant(tree)
        try{
            if(!alreadyGranted){
                require((result.flags and READ)==READ)
                acquire(tree,READ)
                check(hasGrant(tree))
            }
            save(candidate,pickerAuthorization)
        }catch(e:Exception){
            if(!alreadyGranted && previous!=candidate && hasGrant(tree))runCatching{release(tree,READ)}
            throw e
        }
        if(previous!=null && previous!=candidate && !overlap(previous,privateTree))
            runCatching{release(Uri.parse(previous),GRANT)}
        return true
    }

    private fun validateSharedTree(tree:Uri,privateTree:String?) {
        require(tree.scheme=="content" && !tree.authority.isNullOrBlank() &&
            DocumentsContract.isTreeUri(tree) && DocumentsContract.getTreeDocumentId(tree).isNotBlank())
        require(!overlap(tree.toString(),privateTree))
    }

    fun overlap(left:String?,right:String?):Boolean {
        if(left==null || right==null)return false
        if(left==right)return true
        return runCatching {
            val a=Uri.parse(left)
            val b=Uri.parse(right)
            if(a.authority!=b.authority)false
            else idsOverlap(DocumentsContract.getTreeDocumentId(a),DocumentsContract.getTreeDocumentId(b))
        }.getOrDefault(false)
    }

    /** Call off the main thread, after the caller has acquired both SAF grants.
     * API 26–28 or providers without descendant queries can only be checked by their IDs.
     * Private backup setup must still insist on a separate folder and an exclusive marker.
     */
    fun providerOverlap(resolver:ContentResolver,left:String?,right:String?):Boolean {
        if(overlap(left,right))return true
        if(left==null || right==null || Build.VERSION.SDK_INT<29)return false
        val a=Uri.parse(left)
        val b=Uri.parse(right)
        if(a.authority==null || a.authority!=b.authority)return false
        val aDoc=runCatching{DocumentsContract.buildDocumentUriUsingTree(a,DocumentsContract.getTreeDocumentId(a))}.getOrNull() ?: return false
        val bDoc=runCatching{DocumentsContract.buildDocumentUriUsingTree(b,DocumentsContract.getTreeDocumentId(b))}.getOrNull() ?: return false
        return runCatching{DocumentsContract.isChildDocument(resolver,aDoc,bDoc)}.getOrDefault(false) ||
            runCatching{DocumentsContract.isChildDocument(resolver,bDoc,aDoc)}.getOrDefault(false)
    }

    // Some providers use opaque IDs; exact equality still protects aliases.
    internal fun idsOverlap(first:String,second:String):Boolean {
        val a=first.trimEnd('/')
        val b=second.trimEnd('/')
        return a==b || a.startsWith("$b/") || b.startsWith("$a/") ||
            (a.endsWith(':') && b.startsWith(a)) || (b.endsWith(':') && a.startsWith(b))
    }
}
