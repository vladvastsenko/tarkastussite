package fi.vladi.tarkastussite

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract

internal object WorkspaceAccess {
    const val PRIVATE_BACKUP_REQUEST=114
    const val GRANT=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun persisted(resolver:ContentResolver,uri:Uri):Boolean=runCatching {
        resolver.persistedUriPermissions.any{it.uri==uri && it.isReadPermission && it.isWritePermission}
    }.getOrDefault(false)

    /** The picker is the authority for the selected tree. Do not query remote child
     * listings (or create Site metadata) while recording the Android grant. */
    fun keepSharedTree(
        tree:Uri, privateTree:String?, acquire:(Uri,Int)->Unit, hasGrant:(Uri)->Boolean,
    ) {
        require(tree.scheme=="content" && !tree.authority.isNullOrBlank() &&
            DocumentsContract.isTreeUri(tree) && DocumentsContract.getTreeDocumentId(tree).isNotBlank())
        require(!overlap(tree.toString(),privateTree))
        if(!hasGrant(tree))acquire(tree,GRANT)
        check(hasGrant(tree))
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
