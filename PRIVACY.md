# 隐私协议（Privacy Policy）

**当前条款版本：`v2`**（与 App 内 [LegalAndOnboarding.kt](ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/LegalAndOnboarding.kt) 保持同步）

---

## 一、纯本地运行与零数据收集

**HyperEnhanced** 不内嵌任何广告 SDK、不包含任何第三方统计/埋点/崩溃上报 SDK、不设云端账号体系，**不会**向开发者或任何无关服务器收集、上传、共享或出售您的个人信息、课表、日程、应用列表、指纹配置、Token 或系统日志。

- **公开稳定版（`publicStable`）**：不含任何第三方/音乐 App Hook，且完全不包含 `DebugCommandProvider` 调试 IPC。
- **调试版 / 私有版（`debug` / `privateStable`）**：包含本地诊断与 `DebugCommandProvider`（仅限具备系统 `DUMP` 权限的 `adb` 调用，不向普通应用开放）。

---

## 二、Android 权限与文件访问清单

| 权限 / 能力 | 用途说明 | 是否上传 |
| :--- | :--- | :--- |
| 系统 SAF Picker API | 文件导入导出全程由用户手动选择目标路径；**不申请 `MANAGE_EXTERNAL_STORAGE`** | 否 |
| 日历读写 | 仅用于用户主动触发的 `.ics` / 预设日程合订集导入与管理 | 否 |
| 通知与精准闹钟 | 仅用于智能早课/午休起床闹钟与上课实时倒计时通知 | 否 |
| 已安装应用查询 | 仅用于在本地界面展示图标与名称，供搜索、筛选和勾选 HMA-OSS / IntentResolver 规则 | 否 |

---

## 三、Root 权限完整路径白名单与边界承诺

授予 KernelSU Root 权限后，本应用仅通过内部最小权限网关执行以下明确且可审计的操作：

1. **宿主配置与健康状态**：向已启用作用域同步开关配置 JSON，读取各 Hook 单元的脱敏状态文件；
2. **权限静默补齐与受控重启**：按用户点击指令为自身包名补齐日历/通知/闹钟权限，或在二次确认后重启作用域进程 / SystemUI / 冷重启；
3. **`HE-systemless-API` 与指纹校准**：读取挂载状态并按用户指令管理校准参数；
4. **小爱 MCP 配置**：在用户启用并确认同步时写入小爱私有目录的 `mcp_servers.json`；
5. **HMA-OSS 环境隐藏**：读写 `/data/misc/hide_my_applist_*/config.json`（原位写入以触发热重载），写入前自动备份至 `/data/system/hyper_enhanced/backups/hma_oss/`（保留最近 10 份）；
6. **PIF 指纹配置**：仅限白名单 4 条路径（`/data/adb/pif.prop`、`/data/adb/pif.json` 及 `playintegrityfix` 模块对应 `custom.pif.*`），写入前自动备份至 `/data/system/hyper_enhanced/backups/pif/`（保留最近 10 份），以及按用户确认重启 `com.google.android.gms.unstable`。

> [!IMPORTANT]
> **硬性红线承诺**：本应用**绝不读取、写入、备份或分发 `keybox.xml` 及任何硬件密钥**，亦绝不访问您的相册、聊天记录、通讯录、短信、浏览器数据或账号密码数据库。

---

## 四、网络请求与本地端口监听清单

本应用默认**完全离线运行**，仅在您明确点击操作时才会发起以下请求或开启本地监听：

1. **在线日历订阅与预设**：拉取您输入的 `.ics` 订阅链接或内置公开节假日订阅源；
2. **小爱课表同步**：在您主动触发导入时，复用本机已登录态直连小米官方课表接口；
3. **官方 Pixel Beta 指纹拉取**：仅在您点击「拉取官方 Beta」时访问 `https://developer.android.com/about/versions/...`（强制校验 HTTPS 协议与官方域名，禁止跨源重定向，并限制响应体上限为 2MB）；
4. **本机回环 MCP 服务**：仅在您手动开启开关后监听 `127.0.0.1:28765`（强制回环地址 + Bearer Token + `Host`/`Origin` 校验），不向局域网或公网开放。

---

## 五、本地日志、备份与数据清除

运行日志与配置备份仅保存在您的本机设备中，并默认对敏感字段脱敏。当您主动导出日志、配置 JSON 或提交公开 Issue 时，**仍请自行复核并剔除**个人课表链接、Token、设备标识等隐私信息。

- **数据清除**：在系统设置中「清除应用数据」或卸载本应用，即可移除本应用自身存储的数据；如需同步清除 Root 备份目录或模块配置文件，请在卸载前通过对应功能清理或恢复。
