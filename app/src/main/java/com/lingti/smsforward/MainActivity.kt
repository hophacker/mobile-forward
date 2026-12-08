package com.lingti.smsforward

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private var refillSims: () -> Unit = {}

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        val webhook = findViewById<EditText>(R.id.webhook)
        val secret = findViewById<EditText>(R.id.secret)
        val device = findViewById<EditText>(R.id.device)
        val enabled = findViewById<Switch>(R.id.enabled)
        val simFields = listOf(findViewById<EditText>(R.id.sim1), findViewById<EditText>(R.id.sim2))
        fun fillSims() = simFields.forEachIndexed { slot, f ->
            if (f.text.isEmpty()) f.setText(prefs.simNumber(slot).ifEmpty { Sims.detectedNumber(this, slot) })
            f.hint = "未读到号码，请手动填写"
        }
        fillSims()
        refillSims = ::fillSims
        fun saveAll() {
            prefs.webhook = webhook.text.toString()
            prefs.secret = secret.text.toString()
            prefs.deviceName = device.text.toString()
            simFields.forEachIndexed { slot, f -> prefs.setSimNumber(slot, f.text.toString()) }
        }
        webhook.setText(prefs.webhook)
        secret.setText(prefs.secret)
        device.setText(prefs.deviceName)
        enabled.isChecked = prefs.enabled
        enabled.setOnCheckedChangeListener { _, on ->
            prefs.enabled = on
            if (on) ForwardService.start(this) else stopService(Intent(this, ForwardService::class.java))
            refresh()
        }
        if (prefs.enabled) ForwardService.start(this)

        findViewById<Button>(R.id.save).setOnClickListener {
            saveAll()
            Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show()
            refresh()
        }
        findViewById<Button>(R.id.test).setOnClickListener {
            saveAll()
            sendTest()
        }
        findViewById<Button>(R.id.battery).setOnClickListener { requestBatteryExemption() }

        val wanted = listOfNotNull(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_PHONE_STATE,
            if (android.os.Build.VERSION.SDK_INT >= 26) Manifest.permission.READ_PHONE_NUMBERS else null,
            if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) requestPermissions(wanted.toTypedArray(), 1)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        refillSims()
        refresh()
    }

    private fun sendTest() {
        if (prefs.webhook.isEmpty()) {
            Toast.makeText(this, "请先填写 webhook 地址", Toast.LENGTH_SHORT).show()
            return
        }
        Thread {
            val r = Feishu.sendPost(prefs.webhook, prefs.secret, "📩 测试消息",
                listOf("短信转发已连通", "", prefs.deviceName))
            prefs.log(if (r.ok) "✅ 测试消息发送成功" else "❌ 测试失败: ${r.detail}")
            runOnUiThread {
                Toast.makeText(this, if (r.ok) "发送成功" else "发送失败，见下方记录", Toast.LENGTH_SHORT).show()
                refresh()
            }
        }.start()
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        val pm = getSystemService(PowerManager::class.java)
        val intent = if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        } else {
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        }
        startActivity(intent)
    }

    private fun refresh() {
        val sms = checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        findViewById<TextView>(R.id.status).text = listOf(
            if (prefs.enabled) "转发：开启" else "转发：已暂停",
            if (sms) "短信权限：已授权" else "短信权限：未授权",
            if (prefs.webhook.isNotEmpty()) "Webhook：已配置" else "Webhook：未配置",
            if (battery) "后台：不受限" else "后台：可能被系统限制",
        ).joinToString("\n")

        val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA)
        findViewById<TextView>(R.id.log).text = prefs.logs()
            .joinToString("\n") { (t, m) -> "${fmt.format(Date(t))}  $m" }
            .ifEmpty { "暂无" }
    }
}
