package com.lingti.smsforward

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i(TAG, "onReceive ${intent.action} extras=${intent.extras?.keySet()}")
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val prefs = Prefs(context)
        if (!prefs.enabled) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return

        val subId = intent.getIntExtra("subscription", intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1))
        val sim = if (subId >= 0) Sims.bySubId(context, subId) else null
        parts.groupBy { it.displayOriginatingAddress ?: "未知号码" }.forEach { (sender, msgs) ->
            val body = msgs.joinToString("") { it.displayMessageBody ?: "" }
            if (!firstSighting("$sender|${msgs.first().timestampMillis}|$body")) return@forEach
            enqueue(context, sender, body, msgs.first().timestampMillis, sim?.label.orEmpty(), sim?.number.orEmpty())
            prefs.log("收到 $sender: ${body.take(40)}")
        }
    }

    companion object {
        private const val TAG = "SmsForward"
        private val seen = LinkedHashSet<String>()

        // The manifest receiver and the service's runtime receiver both see each SMS.
        @Synchronized
        private fun firstSighting(key: String): Boolean {
            if (!seen.add(key)) return false
            if (seen.size > 200) seen.remove(seen.first())
            return true
        }

        fun enqueue(context: Context, sender: String, body: String, time: Long, sim: String, to: String) {
            val req = OneTimeWorkRequestBuilder<ForwardWorker>()
                .setInputData(workDataOf("sender" to sender, "body" to body, "time" to time, "sim" to sim, "to" to to))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
