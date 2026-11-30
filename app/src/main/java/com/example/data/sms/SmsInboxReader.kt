package com.example.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.domain.engine.SmsTransactionEngine

data class RawSmsMessage(
    val id: String,
    val sender: String,
    val body: String,
    val timestampMillis: Long
)

/**
 * Native Android SMS inbox reader with strict runtime permission enforcement,
 * immediate in-memory OTP/noise filtering, and zero raw message logging.
 */
object SmsInboxReader {

    fun hasReadSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    fun hasReceiveSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

    /**
     * Reads financial SMS messages from the native Android SMS inbox since [sinceMillis].
     * Non-financial messages, OTPs, PINs, CVVs, and promotional texts are discarded immediately
     * in memory and never returned or logged.
     */
    fun readRecentFinancialSms(
        context: Context,
        sinceMillis: Long,
        maxMessages: Int = 250
    ): Result<List<RawSmsMessage>> {
        if (!hasReadSmsPermission(context)) {
            return Result.failure(SecurityException("SMS read permission is not granted."))
        }
        return try {
            val results = mutableListOf<RawSmsMessage>()
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )
            val selection = "${Telephony.Sms.DATE} >= ?"
            val selectionArgs = arrayOf(sinceMillis.coerceAtLeast(0L).toString())
            val sortOrder = "${Telephony.Sms.DATE} DESC"

            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)

                var scanned = 0
                while (cursor.moveToNext() && scanned < maxMessages) {
                    scanned++
                    val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else scanned.toString()
                    val sender = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                    val timestamp = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()

                    // Immediately filter out OTPs, PINs, CVVs, spam, and personal chats in memory
                    if (!SmsTransactionEngine.isOtpOrNoise(sender, body)) {
                        results += RawSmsMessage(
                            id = id,
                            sender = sender,
                            body = body,
                            timestampMillis = timestamp
                        )
                    }
                }
            }
            Result.success(results)
        } catch (se: SecurityException) {
            Result.failure(se)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
