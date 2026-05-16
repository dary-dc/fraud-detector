package com.fraud.detector.util

import android.content.Context
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract

/** Reads a few content providers to enrich the [CallContext] for screening. */
class ContactLookup(private val context: Context) {

    fun isContact(rawNumber: String?): Boolean {
        if (rawNumber.isNullOrBlank()) return false
        val uri: Uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(rawNumber),
        )
        return runCatching {
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
                ?.use { it.count > 0 }
                ?: false
        }.getOrDefault(false)
    }

    fun isInCallLog(rawNumber: String?): Boolean {
        if (rawNumber.isNullOrBlank()) return false
        return runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls._ID),
                "${CallLog.Calls.NUMBER} = ?",
                arrayOf(rawNumber),
                null,
            )?.use { it.count > 0 } ?: false
        }.getOrDefault(false)
    }
}
