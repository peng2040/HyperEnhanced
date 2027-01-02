# HE-systemless-API (`he_systemless_api`)

- **License**: `GPL-3.0-or-later`（详见本目录 [LICENSE](./LICENSE)）
- **定位**: 为 HyperEnhanced 提供统一的 **系统分区 Systemless Overlay/Bind 覆写 API** 与 **双运行时 Zygisk 后端**，向上层业务暴露声明式挂载契约与 Companion 状态协议。
- **Target ABI / Platform**: Android `arm64-v8a`、Android 15+ (API 35+)、16KB ELF 页对齐
- **核心能力**:
  1. **Systemless Overlay / Bind Mount 引擎**（`systemless_mount.sh`）：在 `post-fs-data` 阶段（早于 `class late_start` 守护进程）读取 `/data/system/hyper_enhanced/systemless_api/mounts.d/*.conf`，支持默认 `overlayfs`（通过轻量 `tmpfs` 暂存层驱动真正内核 CoW，规避 Android `f2fs casefold` 与 `loop` 设备 SELinux 限制，物理分区零写入）、`tmpfs_bind`（合并复制到 `tmpfs` 后 `mount --bind`）与 `bind` 回退，原子写出 `/data/system/hyper_enhanced/systemless_api/mount_status.json`。
  2. **标准 ART / Zygote**（Zygisk API v4，`zygisk/arm64-v8a.so`）— 兼容 KernelSU + Zygisk Next / ReZygisk / Magisk Zygisk。
  3. **HyperOS 4 Rust Runtime**（Zygisk Next API v4 + `hyos_runtime` API v1，`lib/arm64-v8a/libhe_zygisk_zn.so`）— 通过 `zn_modules.txt` 挂载 `/system_ext/bin/hyos_spawner`。

> **合规声明**：`native/core/zygisk_next_abi.h` 仅按公开二进制调用约定独立编写最小 C/C++ 互操作声明，未拷贝或再分发 Zygisk Next（All Rights Reserved）任何源码或二进制。

## 声明式 Mount 配置契约（`mounts.d/<id>.conf`）

目录：`/data/system/hyper_enhanced/systemless_api/mounts.d/*.conf`（纯 `KEY=VALUE`，严禁 `eval`，仅放行白名单路径与字符集）：

| 键 | 必填 | 说明 |
|---|---|---|
| `ID` | 是 | 规则 ID（`[A-Za-z0-9_-]{1,64}`） |
| `ENABLED` | 是 | `1` 启用，其余值跳过 |
| `MODE` | 否 | `overlay`（默认）、`tmpfs_bind` 或 `bind` |
| `TARGET` | 是 | 仅允许 `/mnt/vendor/persist/`、`/system/`、`/vendor/`、`/odm/`、`/product/`、`/system_ext/` 下的绝对路径 |
| `UPPER` | `overlay` / `tmpfs_bind` | 必须位于 `/data/system/hyper_enhanced/` 下。作为跨重启持久化目录，运行时在 `overlay` 模式下自动同步进 `overlay_tmpfs/<ID>/upper`（共享 `32M` `tmpfs` 暂存层）以规避 Android `f2fs casefold` 与 `loop` 设备 SELinux 限制；在 `tmpfs_bind` 模式下先将 `TARGET` 与 `UPPER` 合并复制到 `overlay_tmpfs/<ID>/bind` 后执行 `mount --bind`；两者均支持写入后调用 `systemless_mount.sh sync <ID>` 原子回写 `UPPER` |
| `WORK` | 否 | 预留字段（`overlay` 模式下自动使用 `overlay_tmpfs/<ID>/work`） |
| `SRC` | `bind` | 必须位于 `/data/system/hyper_enhanced/` 下 |
| `OWNER` | 否 | 例如 `system:system` |
| `SECONTEXT` | 否 | 例如 `u:object_r:vendor_fingerprint_data_file:s0` |
| `ALLOW_EMPTY_UPPER` | 否 | `1` 允许空 `UPPER` 目录（如首次校准写时复制场景） |
| `VERIFY_FILE` | 否 | 挂载前校验存在的非空文件名（不含 `/` 或 `..`） |

## 原生分层

```text
native/
├── core/                  # Layer 1 (STATIC he_zygisk_core): Zygisk v4 + hyos_runtime ABI、日志、配置、协议、注册表
├── targets/health_beacon/ # Layer 2 (STATIC he_zygisk_target_health_beacon): ART 与 hyos_runtime 心跳探针
├── companion/             # Layer 3a (STATIC he_zygisk_companion): Root 白名单守护，合并双运行时状态
├── entry/                 # Layer 3b (SHARED hyper_enhanced_zygisk -> zygisk/arm64-v8a.so)
└── entry_zn/              # Layer 3c (SHARED he_zygisk_zn -> lib/arm64-v8a/libhe_zygisk_zn.so)
```

## 构建与打包命令

在 `he-systemless-api/` 目录下独立执行（不依赖根工程 `settings.gradle.kts`）：

```powershell
# 单渠道打包
.\gradlew.bat :packageSystemlessDebug --no-daemon
.\gradlew.bat :packageSystemlessPrivateStable --no-daemon
.\gradlew.bat :packageSystemlessPublicStable --no-daemon

# 全渠道打包
.\gradlew.bat :packageAllSystemless --no-daemon
```

产物自动输出至 `../APKS/`：
- `APKS/HE-systemless-API-debug.zip`
- `APKS/HE-systemless-API-private-stable.zip`
- `APKS/HE-systemless-API-public-stable.zip`

## 状态 Schema

- **Mount 状态**：`/data/system/hyper_enhanced/systemless_api/mount_status.json`
- **Zygisk 状态**：`/data/system/hyper_enhanced/zygisk_status.json`（兼容既有 `ZygiskStatusProbe`）

```json
{
  "unitId": "zygisk_backend",
  "moduleId": "he_systemless_api",
  "moduleVersion": "1.2.0-RC1",
  "versionCode": 6,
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
