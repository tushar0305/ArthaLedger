package com.example.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.domain.engine.SmsTransactionEngine

/**
 * Dynamically registered BroadcastReceiver for real-time incoming financial SMS detection
 * when the user explicitly enables SMS monitoring and grants RECEIVE_SMS permission.
 *
 * Security Contract:
 * - Concatenates multi-part SMS segments per sender cleanly.
 * - Drops OTPs, PINs, CVVs, promotional spam, and personal chats immediately in memory.
 * - Never logs raw SMS message contents.
 */
class FinancialSmsReceiver(
    private val onFinancialSmsReceived: (RawSmsMessage) -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!SmsInboxReader.hasReceiveSmsPermission(context)) return

        val pdus = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (pdus.isEmpty()) return

        // Group multi-part SMS messages by originating sender
        val grouped = LinkedHashMap<String, Pair<StringBuilder, Long>>()
        for (sms in pdus) {
            val sender = sms.displayOriginatingAddress ?: sms.originatingAddress ?: continue
            val bodyPart = sms.messageBody ?: continue
            val ts = sms.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val existing = grouped[sender]
            if (existing == null) {
                grouped[sender] = StringBuilder(bodyPart) to ts
            } else {
                existing.first.append(bodyPart)
            }
        }

        grouped.forEach { (sender, pair) ->
            val fullBody = pair.first.toString()
            val timestamp = pair.second
            if (!SmsTransactionEngine.isOtpOrNoise(sender, fullBody)) {
                onFinancialSmsReceived(
                    RawSmsMessage(
                        id = "live_${timestamp}",
                        sender = sender,
                        body = fullBody,
                        timestampMillis = timestamp
                    )
                )
            }
        }
    }
}
