package com.lingti.smsforward

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager

data class Sim(val slot: Int, val carrier: String, val number: String) {
    val label get() = "卡${slot + 1} $carrier"
}

object Sims {
    fun bySubId(context: Context, subId: Int): Sim? = try {
        sm(context).getActiveSubscriptionInfo(subId)?.let { toSim(context, it) }
    } catch (_: SecurityException) {
        null
    }

    fun all(context: Context): List<Sim> = try {
        sm(context).activeSubscriptionInfoList.orEmpty().map { toSim(context, it) }.sortedBy { it.slot }
    } catch (_: SecurityException) {
        emptyList()
    }

    private fun sm(context: Context) = context.getSystemService(SubscriptionManager::class.java)

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun toSim(context: Context, info: SubscriptionInfo): Sim {
        val manual = Prefs(context).simNumber(info.simSlotIndex)
        val detected = runCatching {
            if (Build.VERSION.SDK_INT >= 33) sm(context).getPhoneNumber(info.subscriptionId) else info.number
        }.getOrNull().orEmpty()
        return Sim(info.simSlotIndex, info.displayName?.toString().orEmpty(), manual.ifEmpty { normalize(detected) })
    }

    fun detectedNumber(context: Context, slot: Int): String = try {
        @Suppress("DEPRECATION")
        sm(context).activeSubscriptionInfoList.orEmpty().firstOrNull { it.simSlotIndex == slot }
            ?.let { if (Build.VERSION.SDK_INT >= 33) sm(context).getPhoneNumber(it.subscriptionId) else it.number }
            .orEmpty().let(::normalize)
    } catch (_: Exception) {
        ""
    }

    private fun normalize(n: String) = n.removePrefix("+86").trim()
}
