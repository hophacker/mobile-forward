package com.lingti.smsforward

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Feishu {
    class Result(val ok: Boolean, val retryable: Boolean, val detail: String)

    fun sendPost(webhook: String, secret: String, title: String, lines: List<String>): Result {
        val content = JSONArray()
        lines.forEach { content.put(JSONArray().put(JSONObject().put("tag", "text").put("text", it))) }
        val body = JSONObject()
            .put("msg_type", "post")
            .put("content", JSONObject().put("post", JSONObject().put("zh_cn",
                JSONObject().put("title", title).put("content", content))))
        if (secret.isNotEmpty()) {
            val ts = System.currentTimeMillis() / 1000
            body.put("timestamp", ts.toString()).put("sign", sign(ts, secret))
        }
        return post(webhook, body.toString())
    }

    // Feishu signs with "timestamp\nsecret" as the HMAC key over an empty message.
    private fun sign(ts: Long, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec("$ts\n$secret".toByteArray(), "HmacSHA256"))
        return Base64.encodeToString(mac.doFinal(ByteArray(0)), Base64.NO_WRAP)
    }

    private fun post(url: String, json: String): Result {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            return Result(false, false, "webhook 地址无效: ${e.message}")
        }
        return try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(json.toByteArray()) }
            val status = conn.responseCode
            val text = (if (status < 400) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            val code = runCatching { JSONObject(text).optInt("code", -1) }.getOrDefault(-1)
            when {
                status in 200..299 && code == 0 -> Result(true, false, "ok")
                status >= 500 || status == 429 || code == 11232 -> Result(false, true, "HTTP $status $text")
                else -> Result(false, false, "HTTP $status $text")
            }
        } catch (e: Exception) {
            Result(false, true, "${e.javaClass.simpleName}: ${e.message}")
        } finally {
            conn.disconnect()
        }
    }
}
