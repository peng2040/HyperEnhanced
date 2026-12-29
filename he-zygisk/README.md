# HE-Zygisk Backend (`he_zygisk`)

- **License**: `GPL-3.0-or-later`（详见本目录 [LICENSE](./LICENSE)）
- **定位**: 为 HyperEnhanced 未来原生功能提供**通用双运行时 Zygisk 后端接口**（纯后端，不含手机端 CLI；面向开发者与 LLM Coding Agent 的 `hectl` 位于仓库根目录 `tools/hectl/`）
- **Target ABI / Platform**: Android `arm64-v8a`、Android 15+ (API 35+)、16KB ELF 页对齐
- **双运行时支持**:
  1. **标准 ART / Zygote**（Zygisk API v4，`zygisk/arm64-v8a.so`）— 兼容 KernelSU + Zygisk Next / ReZygisk / Magisk Zygisk
  2. **HyperOS 4 Rust Runtime**（Zygisk Next API v4 + `hyos_runtime` API v1，`lib/arm64-v8a/libhe_zygisk_zn.so`）— 通过 `zn_modules.txt` 挂载 `/system_ext/bin/hyos_spawner`（无 ART / 无 JNI 的原生应用进程回调）

> **合规声明**：`native/core/zygisk_next_abi.h` 仅按公开二进制调用约定独立编写最小 C/C++ 互操作声明，未拷贝或再分发 Zygisk Next（All Rights Reserved）任何源码或二进制。

## 架构分层

```text
native/
├── core/                  # Layer 1 (STATIC he_zygisk_core): Zygisk v4 + Zygisk Next hyos_runtime ABI、脱敏日志、原子写盘、只读配置、受限 Companion 协议、双运行时目标注册表
├── targets/health_beacon/ # Layer 2 (STATIC he_zygisk_target_health_beacon): ART 与 hyos_runtime 内置心跳探针目标
├── companion/             # Layer 3a (STATIC he_zygisk_companion): Root 上下文白名单指令守护（仅 Ping / ReadConfig / WriteStatus），合并双运行时状态
├── entry/                 # Layer 3b (SHARED hyper_enhanced_zygisk -> zygisk/arm64-v8a.so): 仅导出 zygisk_module_entry & zygisk_companion_entry
└── entry_zn/              # Layer 3c (SHARED he_zygisk_zn -> lib/arm64-v8a/libhe_zygisk_zn.so): 仅导出 zn_module & zn_companion_module
```

### 后续接入新原生目标

- **ART / Zygote 目标**：实现 `he::core::ZygiskTarget` 并注册至 `entry/zygisk_entry.cpp` 的 `ensure_targets_registered()`。
- **HyperOS 4 `hyos_runtime` 目标**：实现 `he::core::HyosTarget` 并注册至 `entry_zn/zn_hyos_entry.cpp` 的 `ensure_hyos_targets_registered()`（回调内严禁启动线程或依赖继承锁，遵循 post-fork 安全准则）。

## 构建与打包命令

在 `he-zygisk/` 目录下独立执行（不依赖根工程 `settings.gradle.kts`）：

```powershell
# 单渠道打包
.\gradlew.bat :packageZygiskDebug --no-daemon
.\gradlew.bat :packageZygiskPrivateStable --no-daemon
.\gradlew.bat :packageZygiskPublicStable --no-daemon

# 全渠道打包
.\gradlew.bat :packageAllZygisk --no-daemon
```

产物自动输出至 `../APKS/`：
- `APKS/he-zygisk-debug.zip`
- `APKS/he-zygisk-private-stable.zip`
- `APKS/he-zygisk-public-stable.zip`

## `zygisk_status.json` Schema

路径：`/data/system/hyper_enhanced/zygisk_status.json`（由 Companion 原子写出，`0644`，合并 ART 与 `hyos_runtime` 双运行时状态）：

```json
{
  "unitId": "zygisk_backend",
  "moduleId": "he_zygisk",
  "moduleVersion": "1.1.0-RC1",
  "versionCode": 5,
  "channel": "private-stable",
  "apiVersion": 4,
  "active": true,
  "disabled": false,
  "ok": true,
  "state": "OK",
  "runtimes": ["zygisk_v4", "hyos_runtime"],
  "loadedTargets": ["health_beacon", "hyos_health_beacon"],
  "ts": 1798047000000,
  "error": ""
}
```
