package com.mohabfawzy.agentdroid.ui.ai.actions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.mohabfawzy.agentdroid.ai.model.ContactMatch
import com.mohabfawzy.agentdroid.ai.model.ContactNumber
import com.mohabfawzy.agentdroid.ai.model.ContactResolver
import com.mohabfawzy.agentdroid.ai.model.waDigitsOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PhoneRow(val contactId: Long, val displayName: String, val number: String, val isSuperPrimary: Boolean)

/**
 * Finds the contact the owner named: an exact name, else names starting with it, else names containing it.
 * The first level with any match decides. One contact gives [ContactMatch.One] with every one of its
 * numbers (never a pick between them); several give up to 3 names.
 */
fun pickContact(rows: List<PhoneRow>, query: String): ContactMatch {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return ContactMatch.None
    val contacts = rows.groupBy { it.contactId }.values
    val levels = listOf<(String) -> Boolean>({ it == q }, { it.startsWith(q) }, { it.contains(q) })
    for (matches in levels) {
        val found = contacts.filter { matches(it.first().displayName.trim().lowercase()) }
        when {
            found.isEmpty() -> continue
            found.size == 1 -> return ContactMatch.One(found.single().first().displayName, numbersOf(found.single()))
            else -> return ContactMatch.Several(found.take(3).map { it.first().displayName })
        }
    }
    return ContactMatch.None
}

private fun numbersOf(rows: List<PhoneRow>): List<ContactNumber> =
    rows.groupBy { row -> row.number.filter { it.isDigit() || it == '+' } }.values.map { same ->
        val first = same.first().number
        ContactNumber(
            number = first,
            waDigits = same.firstNotNullOfOrNull { waDigitsOf(it.number) },
            isSuperPrimary = same.any { it.isSuperPrimary },
        )
    }

/** Escapes LIKE wildcards; the query must use ESCAPE '\'. */
internal fun escapeLike(text: String) = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

/** Reads the phone's contacts. Never logs a name or a number. */
class AndroidContactResolver(private val context: Context) : ContactResolver {
    override suspend fun resolve(name: String): ContactMatch {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return ContactMatch.PermissionMissing
        }
        val q = name.trim()
        if (q.isEmpty()) return ContactMatch.None
        val rows = try {
            withContext(Dispatchers.IO) { query(q) }
        } catch (_: SecurityException) {
            return ContactMatch.PermissionMissing
        }
        return pickContact(rows, q)
    }

    private fun query(q: String): List<PhoneRow> {
        val rows = mutableListOf<PhoneRow>()
        context.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.IS_SUPER_PRIMARY),
            "${Phone.DISPLAY_NAME} LIKE ? ESCAPE '\\'",
            arrayOf("%${escapeLike(q)}%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(2) ?: continue
                rows += PhoneRow(c.getLong(0), c.getString(1) ?: continue, number, c.getInt(3) != 0)
            }
        }
        return rows
    }
}
