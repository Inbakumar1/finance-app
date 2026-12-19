package com.inbakumar.finance.app.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.inbakumar.finance.core.sms.SmsMessage

/**
 * The phone's SMS inbox, read on the phone. Only the sender, text and time are read, and only
 * from [fromMillis] on. Nothing is sent anywhere: the app has no internet permission.
 */
object SmsInbox {
    fun canRead(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    fun read(context: Context, fromMillis: Long, limit: Int = 5_000): List<SmsMessage> {
        if (!canRead(context)) return emptyList()
        val out = ArrayList<SmsMessage>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} >= ?",
            arrayOf(fromMillis.toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            val id = c.getColumnIndexOrThrow(Telephony.Sms._ID)
            val address = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val body = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val date = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (c.moveToNext() && out.size < limit) {
                out += SmsMessage(c.getLong(id), c.getString(address).orEmpty(), c.getString(body).orEmpty(), c.getLong(date))
            }
        }
        return out
    }
}
