package com.simguard.app.telecom

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class ContactMatch(
    val isContact: Boolean,
    val displayName: String?
)

class ContactsLookupHelper(private val context: Context) {

    fun lookup(phoneNumber: String?): ContactMatch {
        if (phoneNumber.isNullOrBlank()) return ContactMatch(false, null)
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return ContactMatch(false, null)

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    ContactMatch(isContact = true, displayName = name)
                } else {
                    ContactMatch(isContact = false, displayName = null)
                }
            } ?: ContactMatch(isContact = false, displayName = null)
        } catch (_: Exception) {
            ContactMatch(isContact = false, displayName = null)
        }
    }
}
