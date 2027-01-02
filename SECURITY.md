# 安全政策（Security Policy）

## 支持的版本

| 版本分支 | 安全更新支持 |
| :--- | :--- |
| `main` 最新提交 | ✅ 支持 |
| 最新 Canary / Release 预发布版 | ✅ 支持 |
| 已删除/历史旧版本 | ❌ 不再支持 |

## 报告安全漏洞

**请勿通过公开 Issue 披露尚未修复的安全漏洞、提权缺陷或隐私泄露路径。**

请通过 GitHub 官方私密漏洞报告通道提交：

1. 前往仓库 **Security → Advisories → Report a vulnerability**（[点击新建私密漏洞报告](https://github.com/peng2040/HyperEnhanced/security/advisories/new)）。
2. 提供以下信息（请先去除任何个人凭据、Token、课表隐私 URL 或真实账号）：
   - 影响范围（主 App / 指定 Hook 模块 / `RootGateway` / `DebugCommandProvider` / `he-systemless-api` / `hectl`）
   - 环境信息（HyperEnhanced 版本与渠道、HyperOS / Android 版本、LSPosed / KernelSU 版本）
   - 最小复现步骤与潜在影响分析

维护者将在收到报告后尽快评估并同步修复进展。

## 核心安全边界说明

- **Root 最小权限**：所有特权动作统一经过 `RootGateway`（启动期一次性策略冻结）与 `RootHardSafety` 硬保护，严禁任意 Shell 命令执行或强停受保护系统进程。
- **调试 IPC 隔离**：`DebugCommandProvider` 强制声明 `android.permission.DUMP`，仅存在于 `debug` / `privateStable`，`publicStable` 构建期彻底剔除（由 CI 自动校验）。
- **默认脱敏**：日志中心、`hectl` 输出与诊断包导出默认经 `LogRedactor` 脱敏，并保留 `DebugAction` / `CLI` 审计轨迹。
- **签名与供应链**：对外公开包须由独立签名密钥构建，严禁将任何私钥、口令或 `keystore.properties` 提交至仓库。
