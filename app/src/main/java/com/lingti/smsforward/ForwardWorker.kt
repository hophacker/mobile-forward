package com.lingti.smsforward

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ForwardWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        val sender = inputData.getString("sender") ?: return Result.failure()
        val body = inputData.getString("body") ?: ""
        val time = inputData.getLong("time", System.currentTimeMillis())
        val sim = inputData.getString("sim") ?: ""
        val to = inputData.getString("to") ?: ""

        if (prefs.webhook.isEmpty()) {
            prefs.log("未配置 webhook，丢弃来自 $sender 的短信")
            return Result.failure()
        }

        val meta = listOf(
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(time)),
            prefs.deviceName,
            sim,
        ).filter { it.isNotEmpty() }.joinToString(" · ")

        val title = if (to.isEmpty()) "📩 $sender" else "📩 $sender → $to"
        val r = Feishu.sendPost(prefs.webhook, prefs.secret, title, listOf(body, "", meta))
        return when {
            r.ok -> { prefs.log("✅ 已转发 $sender"); Result.success() }
            r.retryable && runAttemptCount < 20 -> { prefs.log("⏳ 重试 $sender: ${r.detail}"); Result.retry() }
            else -> { prefs.log("❌ 转发失败 $sender: ${r.detail}"); Result.failure() }
        }
    }
}
