# HyperEnhanced KernelSU Zygisk Backend & `hectl` CLI

- **License**: `GPL-3.0-or-later`（详见本目录 [LICENSE](./LICENSE)）
- **Target ABI / Platform**: Android `arm64-v8a`、Android 15+ (API 35+)、16KB ELF 页对齐
- **Zygisk ABI**: Zygisk API v4（兼容 KernelSU + Zygisk Next / ReZygisk / Magisk Zygisk）

## 架构分层

```text
native/
├── core/                  # Layer 1 (STATIC he_zygisk_core): Zygisk API v4 封装、脱敏日志、原子写盘、只读配置、受限 Companion 协议、目标注册表
├── targets/health_beacon/ # Layer 2 (STATIC he_zygisk_target_health_beacon): M1 内置心跳探针目标（system_server & com.hyper.enhanced）
├── companion/             # Layer 3a (STATIC he_zygisk_companion): Root 上下文白名单指令守护（仅 Ping / ReadConfig / WriteStatus）
├── entry/                 # Layer 3b (SHARED hyper_enhanced_zygisk -> zygisk/arm64-v8a.so): 仅导出 zygisk_module_entry & zygisk_companion_entry
└── hectl/                 # 原生 arm64-v8a CLI 二进制 (system/bin/hectl): 在线 DebugCommandProvider IPC + 离线急救双平面
```

## 构建与打包命令

在 `hma-zygisk/` 目录下独立执行（不依赖根工程 `settings.gradle.kts`）：

```powershell
# 单渠道打包
.\gradlew.bat :packageZygiskDebug --no-daemon
.\gradlew.bat :packageZygiskPrivateStable --no-daemon
.\gradlew.bat :packageZygiskPublicStable --no-daemon

# 全渠道打包
.\gradlew.bat :packageAllZygisk --no-daemon
```

产物自动输出至 `../APKS/`：
- `APKS/HyperEnhanced-Zygisk-debug.zip`
- `APKS/HyperEnhanced-Zygisk-private-stable.zip`
- `APKS/HyperEnhanced-Zygisk-public-stable.zip`

## `zygisk_status.json` Schema

路径：`/data/system/hyper_enhanced/zygisk_status.json`（由 Companion 经 `.zygisk_status.<pid>.tmp` + `rename` 原子写出，`0644`）：

```json
{
  "unitId": "zygisk_backend",
  "moduleId": "hyper_enhanced_zygisk",
  "moduleVersion": "1.1.0-RC1",
  "versionCode": 5,
  "channel": "debug",
  "apiVersion": 4,
  "active": true,
  "disabled": false,
  "ok": true,
  "state": "OK",
  "loadedTargets": ["health_beacon"],
  "ts": 1798047000000,
  "error": ""
}
```
