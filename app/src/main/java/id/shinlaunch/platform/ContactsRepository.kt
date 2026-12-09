package id.shinlaunch.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContactHit(val name: String, val lookupKey: String, val contactId: Long)

class ContactsRepository(private val context: Context) {
    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Pencarian lokal di perangkat. Query tidak dikirim ke mana pun. */
    suspend fun search(query: String, limit: Int = 5): List<ContactHit> = withContext(Dispatchers.IO) {
        if (!hasPermission() || query.isBlank()) return@withContext emptyList()
        val out = mutableListOf<ContactHit>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} LIKE ?",
                arrayOf("%${query.trim()}%"),
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC",
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val name = c.getString(2) ?: continue
                    out += ContactHit(name, c.getString(1) ?: continue, c.getLong(0))
                }
            }
        }
        out
    }

    fun openIntent(hit: ContactHit): Intent =
        Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.getLookupUri(hit.contactId, hit.lookupKey))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
