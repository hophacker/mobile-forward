# mobile-forward · 短信转发到飞书

把一台 Android 手机收到的**短信**，实时转发到**飞书群**（自定义机器人 Webhook）。适合把备用机 / 公司号码 / 验证码卡放在抽屉里，所有短信在飞书里统一查看。

![demo](docs/images/hero.png)

[English summary](#english)

---

## 功能

- **实时转发**：收到短信几秒内出现在飞书群里，长短信自动拼接成一条。
- **双卡识别**：消息里标明是哪张卡（卡1 / 卡2 + 运营商）收到的，并可显示本机号码：`📩 发件人 → 本机号码`。
- **签名校验**：支持飞书机器人的「签名校验」安全设置，Webhook 地址泄露也无法被冒用。
- **不丢消息**：转发交给 WorkManager，断网时排队、恢复网络后自动补发，失败按指数退避重试。
- **后台保活**：前台服务常驻 + 开机自启 + 应用更新后自启，针对华为 / 荣耀等国产 ROM 的后台冻结做了处理（见[后台保活](#后台保活必读)）。
- **零依赖服务端**：手机直接调用飞书 Webhook，不需要自己的服务器。
- **本地记录**：App 首页显示最近 100 条接收 / 转发记录，便于排查。

| 设置页 | 最近记录 | 常驻通知 |
| --- | --- | --- |
| <img src="docs/images/app-settings.png" width="260"> | <img src="docs/images/app-log.png" width="260"> | <img src="docs/images/notification.png" width="260"> |

飞书群里收到的样子：

<img src="docs/images/feishu.png" width="640">

## 工作原理

```
短信到达 ──► SMS_RECEIVED 广播
              │  （清单注册的接收器 + 前台服务里动态注册的接收器，按内容去重）
              ▼
         SmsReceiver：按发件人拼接长短信，识别卡槽 / 本机号码
              ▼
         WorkManager 任务（需要联网；失败指数退避，最多 20 次）
              ▼
         ForwardWorker ──HTTPS POST──► 飞书自定义机器人 Webhook ──► 飞书群
```

消息格式（飞书富文本 `post`）：

```
📩 <发件人> → <本机号码>
<短信正文>

<接收时间> · <设备名称> · 卡N <运营商>
```

## 环境要求

- Android 7.0（API 24）及以上，带 SIM 卡、能接收短信的真机
- 一个飞书群，以及在群里添加机器人的权限
- 自己编译需要：JDK 17、Android SDK 35（`compileSdk 35`）

## 快速开始

### 1. 在飞书群里创建机器人

> 飞书**网页版不能添加自定义机器人**，请用飞书桌面端或手机端。

1. 建一个只有自己的群（例如「手机短信」）。短信里常有验证码和银行通知，**不要用多人群**。
2. 群设置 → **群机器人** → **添加机器人** → **自定义机器人**，起个名字（如「短信转发」）。
3. 安全设置里勾选 **签名校验**（推荐）。
4. 记下 **Webhook 地址**（`https://open.feishu.cn/open-apis/bot/v2/hook/...`）和 **签名密钥**。

### 2. 编译并安装

```bash
git clone https://github.com/hophacker/mobile-forward.git
cd mobile-forward
./gradlew assembleDebug            # 需要 JDK 17；Android SDK 路径写在 local.properties 或 ANDROID_HOME
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

也可以直接用 Android Studio 打开项目运行。

### 3. 配置 App

1. 打开「短信转发」，允许 **短信**、**电话** 权限（电话权限用于识别是哪张卡收到的）。
2. 填写 **Webhook 地址**、**签名密钥**（没开签名校验就留空）、**设备名称**。
3. 双卡手机填写 **卡1 / 卡2 本机号码**。多数运营商（如中国电信）不在 SIM 卡里写入本机号码，App 读不到时需要手动填写；不填则标题只显示发件人。
4. 点 **发送测试**，飞书群里应收到「📩 测试消息」。
5. 点 **允许后台运行（关闭电池优化）**，并完成下一节的后台保活设置。
6. 用另一部手机给它发一条短信，确认飞书群里收到。

## 后台保活（必读）

「发送测试」能成功，只说明 App 在前台时网络和 Webhook 没问题；**真正的短信能否转发，取决于系统会不会在后台冻结 App**。

### 华为 / 荣耀（EMUI / HarmonyOS / MagicOS）

华为的 PowerGenie 会在 App 离开前台约一分钟后把它“冻结”：短信广播被延迟、网络被切断。系统自带的「忽略电池优化」对它**无效**。需要：

1. **设置 → 应用和服务 → 应用启动管理 → 短信转发**：关闭「自动管理」，在弹窗里打开 **允许自启动、允许关联启动、允许后台活动** 三个开关。
2. 保留通知栏里的「短信转发运行中」常驻通知（这是前台服务，不要关掉它的通知渠道）。
3. 在多任务界面把 App 下拉**锁定**，防止一键清理时被杀。

判断是否生效：`adb logcat | grep -E "proxyBroadcast:\[com.lingti.smsforward\]|transition to: hibernation"`，正常情况下不应再出现 `proxy:true` / `hibernation`。

4. **关闭「验证码安全保护」**：信息 → 右上角 ⋮ → 设置 → 高级 → 验证码安全保护。它默认开启，开着时系统识别为验证码的短信**只交给系统信息 App**，其他 App 收不到广播，所以普通通知能转发、验证码（银行、云厂商、税务……）一条都不转发。也可以用 adb：

   ```bash
   adb shell settings put system verifition_sms_protect_enable 0   # 键名里的拼写是华为的原样
   ```

   关掉后，任何有短信权限的 App 都能读到验证码；只给信得过的 App 短信权限。

### 其他厂商

| 厂商 | 需要打开的设置 |
| --- | --- |
| 小米 / Redmi（MIUI / HyperOS） | 应用设置 → 短信转发 → **自启动** 打开；**省电策略** 设为「无限制」 |
| OPPO / 一加 / realme（ColorOS） | 应用管理 → 短信转发 → 耗电管理 → **允许后台运行**、**允许自启动** |
| vivo / iQOO（OriginOS） | i管家 → 应用管理 → 权限管理 → **自启动**；电池 → 后台耗电管理 → **允许后台高耗电** |
| 三星（One UI） | 设置 → 电池 → 后台使用限制 → 把短信转发加入 **从不休眠的应用** |

各家 ROM 菜单名称会随版本变化，原则是一样的：**允许自启动 + 允许后台活动 + 不做省电限制**。

### 用 adb 免触屏完成设置（可选）

```bash
PKG=com.lingti.smsforward
adb shell pm grant $PKG android.permission.RECEIVE_SMS
adb shell pm grant $PKG android.permission.READ_PHONE_STATE
adb shell pm grant $PKG android.permission.READ_PHONE_NUMBERS
adb shell dumpsys deviceidle whitelist +$PKG          # 加入电池优化白名单
adb shell cmd appops set $PKG RUN_ANY_IN_BACKGROUND allow
```

华为的「应用启动管理」无法用 adb 命令直接修改，仍需在设置里手动切换（或用 `uiautomator` 点击）。

## 常见问题

**飞书没收到，App「最近记录」里也没有“收到 …”**
短信广播没送到 App。先确认这条短信真的是普通 SMS（见下一条），再检查[后台保活](#后台保活必读)设置。

**普通短信都能转发，唯独验证码短信不转发（华为 / 荣耀）**
系统的「验证码安全保护」把验证码短信拦在了系统信息 App 里，见[华为 / 荣耀](#华为--荣耀emui--harmonyos--magicos)第 4 步。

**对方发的是 iMessage / 5G 消息 / 华为畅连消息**
这些走的是数据通道而不是运营商短信，Android 不会发出 `SMS_RECEIVED` 广播，本 App 收不到。彩信（MMS）目前也不转发。

**「最近记录」显示 ❌ 转发失败**
- `code 19021`：签名校验失败 —— 检查签名密钥是否填对、手机时间是否准确（飞书要求时间戳误差在 1 小时内）。
- `code 11232`：触发飞书频率限制，App 会自动重试。
- `HTTP 4xx` 其他：Webhook 地址错误，或机器人已被移出群。

**断网时收到的短信会丢吗？**
不会。转发任务会排队，联网后自动发送；失败最多重试 20 次（指数退避，起始 30 秒）。

**标题里没有本机号码**
运营商没把号码写进 SIM 卡，在 App 里手动填写 卡1 / 卡2 本机号码即可。

**会不会重复转发？**
App 同时用清单接收器和前台服务内的动态接收器监听短信，以提高在国产 ROM 上的送达率；两者按「发件人 + 时间 + 内容」去重，同一条短信只转发一次。

## 隐私与安全

- 短信内容只从手机**直接**发到你配置的飞书 Webhook，不经过任何第三方服务器。
- Webhook 地址、签名密钥、本机号码只保存在手机本地（SharedPreferences），**不会**出现在代码仓库里。
- 强烈建议开启飞书机器人的**签名校验**，并且只把机器人放在私人群里。
- App 不申请读取短信收件箱的权限（`READ_SMS`），只接收新到达的短信。

## 项目结构

```
app/src/main/java/com/lingti/smsforward/
├── SmsReceiver.kt     # 接收 SMS_RECEIVED，拼接长短信、识别卡槽、去重、入队
├── ForwardWorker.kt   # WorkManager 任务：组装消息并调用飞书，决定重试或放弃
├── Feishu.kt          # 飞书 Webhook 客户端（post 富文本 + HmacSHA256 签名）
├── ForwardService.kt  # 前台服务：常驻通知 + 动态注册短信接收器，防止被 ROM 冻结
├── BootReceiver.kt    # 开机 / 应用更新后重新拉起前台服务
├── Sims.kt            # 读取 SIM 卡槽、运营商、本机号码（读不到时用手动填写的值）
├── Prefs.kt           # 本地配置与最近 100 条记录
└── MainActivity.kt    # 设置页
```

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `RECEIVE_SMS` | 接收新短信 |
| `READ_PHONE_STATE` / `READ_PHONE_NUMBERS` | 识别是哪张 SIM 卡收到的、读取本机号码 |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 调用飞书 Webhook，等待联网后再发送 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `POST_NOTIFICATIONS` | 常驻前台服务和它的通知 |
| `RECEIVE_BOOT_COMPLETED` | 开机后自动恢复转发 |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 引导关闭电池优化 |

## 路线图

- [ ] 转发 App 通知（微信、银行 App 等）
- [ ] 未接来电提醒
- [ ] 按发件人 / 关键词过滤
- [ ] 支持更多 Webhook（企业微信、钉钉、Slack、Telegram、自定义 HTTP）

欢迎 Issue 和 PR。

## 许可证

[MIT](LICENSE)

---

## English

**mobile-forward** forwards every SMS an Android phone receives to a **Feishu (Lark) group** through a custom-bot webhook — handy for a spare phone holding a work number or a verification-code SIM.

- Real-time forwarding; multipart messages are joined.
- Dual-SIM aware: shows which slot / carrier received it and, if configured, the phone's own number (`📩 sender → own number`).
- Supports Feishu's **signature verification** (HmacSHA256).
- Reliable: delivery goes through WorkManager — queued while offline, retried with exponential backoff.
- Survives aggressive OEM power managers: foreground service, start on boot / package update, de-duplicated manifest + runtime receivers. On Huawei/Honor you must still set *App launch → manual, allow auto-launch / secondary launch / background activity*.
- No server needed; config (webhook, secret, numbers) lives only on the phone.

Build with JDK 17 + Android SDK 35: `./gradlew assembleDebug`, install the APK, fill in the webhook and secret, tap **发送测试** (send test). RCS / iMessage-style chat messages and MMS are not SMS and are not forwarded.

Licensed under the [MIT License](LICENSE).
