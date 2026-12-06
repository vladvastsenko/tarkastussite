package fi.vladi.tarkastussite

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

internal object WorkspaceAccess {
    const val GRANT=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun persisted(resolver:ContentResolver,uri:Uri):Boolean=runCatching {
        resolver.persistedUriPermissions.any{it.uri==uri && it.isReadPermission && it.isWritePermission}
    }.getOrDefault(false)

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

    // Some providers use opaque IDs; exact equality still protects aliases.
    internal fun idsOverlap(first:String,second:String):Boolean {
        val a=first.trimEnd('/')
        val b=second.trimEnd('/')
        return a==b || a.startsWith("$b/") || b.startsWith("$a/") ||
            (a.endsWith(':') && b.startsWith(a)) || (b.endsWith(':') && a.startsWith(b))
    }
}
