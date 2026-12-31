# HyperEnhanced 本地多对话协作规范（Git Worktree + Local PR / Issue）

> **适用场景：** `HyperEnhanced`（Android Gradle + LSPosed Hook / KernelSU Root / Zygisk）+ Windows（PowerShell / Git Bash）+ AGY 多会话与网页端 Gemini 协同。  
> **核心目标：** 将 GitHub 的“分工开发 → 提 PR → Review / 提 Issue → 返工 → 过 CI 与真机冒烟 → 合并”流程搬到本地，通过物理目录隔离实现真正并行开发，用本地 Issue 与串行合并管控质量、留痕防漏，并减少 AGY 额度消耗。

---

## 一、概念映射、原则与角色分工

### 1. 本地 GitHub 概念映射

| GitHub 概念 | 本地对应实现 |
| :--- | :--- |
| **仓库 Owner / 项目负责人** | **你**（拆任务、派活、控制节奏、真机拍板、最终合入） |
| **Contributor（功能贡献者）** | **各 Worktree 对话**（只碰各自目录与分支，按 Issue 返工） |
| **Maintainer（维护者）** | **主目录 AGY 主对话**（Review、提 Issue、合并、集成验证） |
| **Issue / Backlog** | **平级 `D:\HyperEnhanced\.issues\` 目录**（分支返工单放对应子目录，无关问题丢 `backlog\`） |
| **PR（Pull Request）** | **主对话审查 `git diff main...fix/xxx` 或 `git diff main...feat/xxx`** |
| **CI（测试、构建与冒烟）** | **主对话串行执行单元测试 + 打 Debug APK + 真机冒烟** |

### 2. 四条核心原则

1. **物理隔离且主树唯一：** 唯一主仓库为 `D:\HyperEnhanced\main\`（持有唯一的 `.git` 目录，固定停在 `main`）；每个并行任务只是主仓库 `main` 分支下的**子分支**，通过 `git worktree` 检出到同级目录（如 `D:\HyperEnhanced\fix-minimize_ROOT\`），**不是独立克隆仓库**。本地 Issue 文件统一放在主仓库外的 `D:\HyperEnhanced\.issues\`，不混入任何源码目录。
2. **人工充当总开关：** 本地没有平台事件总线，不由多个 Agent 自动互相派单，统一由你确认后发短指令唤醒对应对话，避免死循环和额度浪费。
3. **串行审查与合并：** 遵循“审一个、合一个”，以最新的 `main` 分支作为下一个待审分支的基准。
4. **主线独占全量验证 + 低成本前置：** 需求梳理与方案设计优先在网页端完成；全量单元测试、Debug APK 打包与真机验证统一在主目录 `main` 执行，且执行前确认无其他对话写入。

### 3. 角色与权限矩阵

| 角色 | 承载位置 / 目录 | 修改源码 | 读写 `.issues/` | 运行 Gradle / 测试 | Git 权限 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Owner** | 你（人工调度） | 否（按需手改） | 审核 / 决定归档 | 可选 / 负责真机冒烟 | 最终拍板 |
| **规划与设计** | 网页端 Gemini | 否 | 否（输出草稿） | 否 | 否 |
| **功能开发（Contributor）** | 独立 Worktree（如 `D:\HyperEnhanced\fix-minimize_ROOT`） | 仅本功能范围 | 默认强隔离下不跨目录读（贴正文）；放行后可读写本分支单 | 默认不跑；大改动/改公共接口可按需跑单模块 `compileDebugKotlin` | 默认强隔离下不执行 `git`（由主对话代管 `git -C` 提交）；放行后仅限本分支 `commit` |
| **Code Review（Maintainer）** | 主目录 `D:\HyperEnhanced\main`（审查模式） | 否（严格只读） | 新建返工单 / Backlog 单；验关 | 否 | 只读命令 |
| **集成验证与打包（CI）** | 主目录 `D:\HyperEnhanced\main`（执行模式） | 仅限合入冲突与集成修复 | 测试失败可提单；更新验证状态 | 是（先单测，后 Debug APK，再真机冒烟） | 代管子分支 `commit`、`merge` 与清理 |

---

## 二、目录结构与分支约定

### 1. 目录布局（平级存放）

Worktree 与 `.issues/` 均放在**主仓库目录之外的同级位置**（父目录 `D:\HyperEnhanced\`），防止污染 `git status`、误提交进分支或触发 IDE/Gradle 索引；目录名尽量简短，以降低 Windows 超长路径报错风险：

```text
D:\HyperEnhanced\
├── .issues\                  # 本地 Issue 中心（脱离 Git 仓库，不污染任何分支）
│   ├── fix-minimize_ROOT\    # 分支 fix/minimize_ROOT 的返工单与测试失败单
│   │   └── 001-example.md
│   ├── backlog\              # 与当前分支无关的问题、技术债与新需求
│   └── archive\              # 已合并且真机验证通过后归档的 Issue 目录
├── main\                     # 唯一主仓库（持有 .git，固定停在 main，负责 Review、合并、CI）
└── fix-minimize_ROOT\        # Worktree 目录（挂载 main 子分支 fix/minimize_ROOT，.git 为链接指针文件）
```

> **主从关系说明：** `D:\HyperEnhanced\fix-minimize_ROOT\.git` 是一个文本指针文件，指向 `D:/HyperEnhanced/main/.git/worktrees/fix-minimize_ROOT`。所有分支、提交记录和对象库均共享自 `main\.git`，与主仓库完全互通。  
> **备选路径（不便在仓库外建目录时）：** 可在主目录内创建 `.local-issues\`，并将其写入 `.git/info/exclude`（仅本机忽略，不改动 `.gitignore`），但仍需注意子 Worktree 跨目录读写权限。  
> **远程托管备选：** 若项目已托管在 GitHub/GitLab 且本机配置了 CLI（如 `gh`），也可改用远程 Issue；让 Agent 调用远程写入命令前建议先人工确认内容。

### 2. 命名规范

* **分支命名：**
  * 主线基准分支：`main`
  * 新功能分支：`feat/<简短功能名>`（如 `feat/login`、`feat/calendar-sync`）
  * 缺陷修复分支：`fix/<简短问题名>`（如 `fix/minimize_ROOT`、`fix/token-refresh`）
* **目录命名：** 与分支名对应，将斜杠 `/` 替换为连字符 `-`：
  * Worktree 目录：`D:\HyperEnhanced\fix-minimize_ROOT`
  * Issue 目录：`D:\HyperEnhanced\.issues\fix-minimize_ROOT\`
* **Issue 文件名：** `<三位递增编号>-<简短英文或拼音slug>.md`（如 `001-coroutine-leak.md`、`002-missing-string-key.md`）。

### 3. 硬性边界与本仓库高冲突区

* **同一分支不能同时检出到两个 Worktree。**
* **本仓库高冲突区（拆分任务时必须明确归属或留到主线集成阶段集中补齐）：**
  * 构建与架构门禁：`settings.gradle.kts`、`build.gradle.kts`、`build-logic/`、`gradle/libs.versions.toml`
  * Android 资源与清单：`strings.xml`、`AndroidManifest.xml`、`app/src/main/resources/META-INF/xposed/*`、`entry-xposed/consumer-rules.pro`、`app/proguard-rules.pro`
  * 公共底座与契约接口：`:core:contract`、`:core:root`、`:core:hook-java`、`:core:ics`、`:platform:root-api`、`:data:api`（`PreferencesSlices` / `HostCatalogRegistry` / `HostConfigJsonCodec`）的公共签名与数据模型
  * 全局注册与声明：`:entry-xposed`（`HyperEnhancedHookEntry.kt`）、`app/.../AppCompositionRoot.kt`、`ui/shell/.../AboutScreen.kt` 开源版权登记区、导航/路由配置
  * 原生模块：`native-runtime/`、`he-systemless-api/`（含原生构建链，尽量避免两个分支同时修改）
* **严禁误提交本地敏感/产物/参考文件：**
  * `local.properties`、`keystore.properties`、`*.jks`、`*.keystore`、`*.p12`
  * `APKS/`、`references/`、`build/`、`.gradle/`、`.kotlin/`、`.cxx/`
  * 硬编码密钥/Token 以及 `.issues/` 目录

---

## 三、本地 Issue 协作机制

### 1. 轻重分级：什么时候建 Issue 文件

* **1～2 条小问题（轻量返工）：** 直接将 Review 结论与修复要求粘贴给对应 Worktree 对话即可，不必强行建 Issue 文件，减少仪式成本。
* **问题 ≥ 3 条、跨轮次返工、测试/真机失败需要留痕，或发现无关技术债：** 落盘到 `D:\HyperEnhanced\.issues\<分支目录名>\`（无关问题放 `backlog\`），避免改动面失控与漏修。

### 2. 分类与流转规则

* **分支返工单（`.issues/<分支>/`）：** 仅记录**必须在本分支闭环**的问题（Blocker / Major、合入后单测/真机失败归因于本分支的问题，以及本轮决定顺手修掉的 Minor）。
* **Backlog 单（`.issues/backlog/`）：** 主对话顺手发现但**与当前分支目标无关**的既有 bug、重构建议或后续需求，避免塞进当前分支扩大改动面。
* **状态流转：**
  * `open`：已由主对话创建，等待对应 Worktree 修复（或等待 Owner 排期）。
  * `fixed`：对应 Worktree 已修复并提交代码，回填了修改文件与 commit 哈希，等待主对话复审。
  * `verified`：主对话已对照验收标准复审通过（或已在主线测试/真机验证通过），可以关闭归档。
  * `wontfix`：经 Owner 确认本轮不修（须写明原因，必要时转存 `backlog\`）。

### 3. 标准 Issue 模板（一问题一文件）

```markdown
---
id: 001
target_branch: fix/minimize_ROOT
target_worktree: ../fix-minimize_ROOT
type: review       # review / test-failure / conflict / smoke-failure / backlog
severity: Major    # Blocker / Major / Minor
status: open       # open / fixed / verified / wontfix
---

## 问题位置
`core/root/src/main/kotlin/.../Example.kt:84`

## 问题描述
说明具体缺陷、潜在风险或回归点。

## 复现 / 依据
主对话 Review `git diff main...fix/minimize_ROOT`（或测试/真机日志）发现的依据。

## 验收标准
1. 具体的修复目标。
2. 需要补充的单测或真机验证点。

## 修复说明（由 worktree 填写）
- 修改文件：
- 关联 commit：
- 自检备注：

## 验关记录（由主对话填写）
- 复审结论：
- 备注：
```

---

## 四、标准协作流程（阶段 0 ～ 阶段 6）

### 阶段 0：任务拆分与前置设计（网页端）

在开多个 AGY 对话之前，先确定以下 4 项：

1. 本批并行任务列表、分支名及各自一句话功能目标。
2. 每个任务允许修改的模块/目录/文件范围（确认不与高冲突区重叠）。
3. 跨功能共享接口或数据结构的签名约定；**若涉及 `:core:contract` / `:core:root` / `:core:hook-java` / `:core:ics` / `:platform:*` / `:data:api` 底层公共接口改动，优先单飞先合入 `main`**。
4. 是否涉及公共配置/资源文件，以及是否需要顺手处理 `.issues\backlog\` 中的某张旧单。

---

### 阶段 1：创建子分支 Worktree 与对应 Issue 目录

在主目录 `D:\HyperEnhanced\main` 确认工作区干净后，创建挂载子分支的 Worktree 与对应的 `.issues` 子目录：

```powershell
# Windows PowerShell（在 D:\HyperEnhanced\main 执行）
git status
git worktree add D:\HyperEnhanced\fix-minimize_ROOT -b fix/minimize_ROOT main
git worktree list

New-Item -ItemType Directory -Force -Path D:\HyperEnhanced\.issues\fix-minimize_ROOT, D:\HyperEnhanced\.issues\backlog, D:\HyperEnhanced\.issues\archive
```

```bash
# Git Bash（等价命令）
git -C /d/HyperEnhanced/main status
git -C /d/HyperEnhanced/main worktree add /d/HyperEnhanced/fix-minimize_ROOT -b fix/minimize_ROOT main
git -C /d/HyperEnhanced/main worktree list
mkdir -p /d/HyperEnhanced/.issues/fix-minimize_ROOT /d/HyperEnhanced/.issues/backlog /d/HyperEnhanced/.issues/archive
```

**本地未入库文件与构建策略（按需）：**
* 默认**不复制** `local.properties` / `keystore.properties` 等 `.gitignore` 文件，回主目录统一构建，节省磁盘与避免争抢 Gradle daemon。
* 若该 Worktree **改动较大或涉及跨模块公共接口**，可按需手动将 `D:\HyperEnhanced\main\local.properties` 复制到对应 Worktree 根目录，仅运行目标子模块的轻量编译检查（如 `.\gradlew.bat :core:root:compileDebugKotlin` 或 `:verifyModuleDependencies`）；**全量单元测试与双 APK `assembleDebug` 仍由主目录统一执行。**

---

### 阶段 2：并行开发与功能提交

在 AGY 中为每个 Worktree 打开独立窗口/对话，启动时附上以下约束模板：

```text
分支和检出已就绪（当前目录已检出主仓库 main 下的子分支 `fix/minimize_ROOT`）。
本次任务目标：<用一句话描述目标>。

【开发约束】
1. 只修改本任务相关文件；建议修改范围：<模块/目录/文件列表>。
2. 保持当前强隔离即可，不需要执行任何 `git` 命令（不要切换分支、commit、merge、rebase 或 push）。
3. 未经说明不要修改公共文件（settings.gradle.kts、build.gradle.kts、build-logic/、strings.xml、AndroidManifest.xml、:core:contract/:core:root/:core:hook-java/:core:ics/:platform:*/:data:api 公共接口、:entry-xposed 注册入口、AppCompositionRoot.kt、AboutScreen.kt、native-runtime/、he-systemless-api/）；如确需改动，请在完成说明中单独列出。
4. 默认不要运行 Gradle 全量构建、测试或打包任务；若本次改动较大或涉及跨模块接口，经确认复制 local.properties 后仅可运行单模块编译检查（如 .\gradlew.bat :<module>:compileDebugKotlin）。
5. 开发完成后，列出本次改动文件、关键逻辑说明、新增/影响的单元测试点与真机验证点，后续 `git status` / `commit` / Review 统一回到主对话处理。
```

**强隔离收口（主对话代管提交）：**

```powershell
# 在拥有 D:\HyperEnhanced 权限的主对话（或本机终端）执行
git -C D:\HyperEnhanced\fix-minimize_ROOT status
git -C D:\HyperEnhanced\fix-minimize_ROOT diff --stat
git -C D:\HyperEnhanced\fix-minimize_ROOT add <改动文件>
git -C D:\HyperEnhanced\fix-minimize_ROOT commit -m "fix: <简短语义化说明>"
```

**共享基线同步约定：**
* 默认禁止子分支自行 `merge` / `rebase` 主线。
* 若并行开发期间 `main` 先合入了共享底层接口（如 `:core:contract` / `:core:root` / `:core:hook-java` / `:data:api`）导致子分支必须跟进，须由你**明确下达同步指令**后，再由主对话（或已放行权限的 Worktree）执行一次基于 `main` 的更新。

**完成标准：** 通过主对话执行 `git -C D:\HyperEnhanced\<dir> status` 确认所有改动已 `commit` 且工作区干净（避免后续 `git diff` 漏审）。

---

### 阶段 3：合并前预检与 Local PR Code Review（串行）

多个分支待合入时，遵循**审一个、合一个**，不基于旧 `main` 一次性审完再盲合。

#### 3.1 发起审查前的 3 步预检（主目录执行）

```powershell
# 1. 确认主目录干净
git -C D:\HyperEnhanced\main status

# 2. 不切目录，确认目标 worktree 已全部 commit
git -C D:\HyperEnhanced\fix-minimize_ROOT status

# 3. 无损预检是否会有合并冲突（Git 2.38+）
git -C D:\HyperEnhanced\main merge-tree --write-tree main fix/minimize_ROOT
```

*第 3 步说明：返回码为 0 且仅输出哈希值，表示可干净合并；报错并列出冲突文件时提前记录。*

#### 3.2 发给 AGY 主对话的 Local PR Review 指令模板

```text
请以资深 Android / HyperOS Hook 工程师身份，对分支 `fix/minimize_ROOT` 合入 `main` 前做一次本地 PR Code Review。
本次任务目标：<用一句话描述目标>。

【执行约束】
1. 严格只读：不要修改任何源码文件，不要执行 git merge / commit / checkout，也不要运行 Gradle、单元测试或打包命令。
2. 控制上下文：先基于 git diff 审查；仅在判断接口兼容性或调用链时按需查阅相关片段。

【请先运行以下只读命令获取变更】
- git log main..fix/minimize_ROOT --oneline
- git diff --stat main...fix/minimize_ROOT
- git diff main...fix/minimize_ROOT
- git merge-tree --write-tree main fix/minimize_ROOT

【重点审查项】
1. 范围与卫生：是否夹带无关修改、调试日志、临时 TODO/注释代码，或误提交 local.properties、keystore.properties、*.jks/*.keystore、APKS/、references/、build/、.cxx/、硬编码密钥、.issues 文件。
2. 公共文件与高冲突区：settings.gradle.kts、build.gradle.kts、strings.xml（重复 key / 硬编码文案）、AndroidManifest.xml（权限 / exported / 组件注册）、Hook 注册入口、AboutScreen.kt 版权登记区、he-systemless-api/。
3. 正确性与 Android/Hook 风险：空安全与边界条件、主线程阻塞、Context/Activity 生命周期泄漏、协程取消与异常遗漏、反射签名/宿主兼容性、Root 权限与 SELinux 边界、已弃用 API 告警。
4. 接口与跨分支兼容：是否修改 :core:contract / :core:root / :core:hook-java / :core:ics / :platform:* / :data:api 公共签名或共享模型，可能影响其他并行分支或现有调用方。
5. 单元测试与真机验证覆盖：核心逻辑是否有对应单测，是否明确列出必须真机验证的宿主/Root/Hook 路径。
6. 需求对齐：是否完整覆盖本次任务目标，是否存在明显过度设计。

【输出格式】
1. 变更摘要（3 句话以内）
2. 合并结论（三选一）：Approve（可合并） / Request Changes（建议改完再合） / Conflict（存在合并冲突）
3. 问题列表（按 Blocker / Major / Minor 分组，无问题写“无”），每条含：`文件路径:行号` + 问题说明 + 修复建议。
4. 合并后验证清单：单元测试类 + 真机冒烟路径。
```

*注：使用三点语法 `main...fix/minimize_ROOT` 只比较目标分支自分叉点以来的自身变更，逻辑与 PR 平台的 Files changed 一致。*

---

### 阶段 4：本地 Issue 提单、返工修复与合并闭环

#### 4.1 结论为 `Request Changes` → 轻量返工或落盘 Issue

* **1～2 条小改动：** 直接复制 Review 问题列表贴回 Worktree 对话修复。
* **≥ 3 条或需留痕追踪：** 发以下指令让主对话落盘 Issue（不动源码）：

```text
请根据刚才对 `fix/minimize_ROOT` 的 Review 结果（或测试/真机失败日志），按本地 Issue 模板在平级目录 `D:\HyperEnhanced\.issues\fix-minimize_ROOT\` 下为每条需要本分支闭环的 Blocker / Major 问题生成独立的 `.md` 文件（命名如 `001-xxx.md`，`status: open`）。

补充规则：
1. 不要修改任何源码文件，不要向 `D:\HyperEnhanced\fix-minimize_ROOT\` 目录写入任何文件。
2. 若发现了与当前分支无关的既有问题或新想法，不要放进 `fix-minimize_ROOT\`，请单独写入 `D:\HyperEnhanced\.issues\backlog\` 并设 `type: backlog`。
3. 生成完成后，仅输出新建 Issue 的文件路径列表、严重程度与一句话标题汇总。
```

#### 4.2 手动唤醒 Worktree 按 Issue 修复

切到 `D:\HyperEnhanced\fix-minimize_ROOT` 对应的 AGY 对话，发一句短指令：

```text
请读取 `..\.issues\fix-minimize_ROOT\` 下所有 `status: open` 的 Issue 文件，逐条按“验收标准”修复并补充/更新对应单测，在本分支提交代码（不要把 `.issues` 或无关文件提交进仓库）。
每修完一条，将该 Issue 的 `status` 改为 `fixed`，并在“修复说明”里填写修改文件、关联 commit 哈希和简短自检备注；全部完成后回复简短汇总。
```

*跨目录沙盒与强隔离提示：若子窗口默认沙盒锁在 Worktree 目录内（无法读取上级 `..\.issues\` 或访问 `main\.git`），**推荐保持强隔离**：直接将 Issue 正文粘贴给子窗口，让其只改代码并回报改动说明；随后回到主对话代管 `git -C` 提交，并由主对话将对应 Issue 的 `status` 改为 `fixed` 及回填 commit 哈希。*

#### 4.3 主对话按 Issue 增量复审并验关

修完回主对话，**只看新增提交的增量 diff**，节省上下文与额度：

```text
分支 `fix/minimize_ROOT` 已按 `D:\HyperEnhanced\.issues\fix-minimize_ROOT\` 中标记为 `fixed` 的 Issue 完成修复并提交。
请严格只读查看 `git log -n 5 main..fix/minimize_ROOT --oneline` 以及上一轮 Review 之后的增量 diff，逐条对照对应 Issue 的“验收标准”复核：
1. 问题已闭环且未引入新风险 → 将该 Issue 的 `status` 改为 `verified`，补齐“验关记录”。
2. 仍未闭环或引入新问题 → 保持 `open` 或新建 Issue，说明原因。
最后直接输出本轮结论：Approve 或 Request Changes。
```

#### 4.4 冲突处理与合并入主线

* **`Conflict`（预检发现合并冲突）：** 公共文件小冲突可在主目录合并时按需保留双方有效内容并排查重复 key；若涉及业务接口重构，建议记录冲突 Issue 后回对应 Worktree 调整并复审。
* **`Approve`（所有 Blocker / Major Issue 均已 `verified` 或经 Owner 标为 `wontfix`）：** 在主目录二选一合入：

```powershell
# 方式 A：保留明确合并节点（类似 Create a merge commit）
git merge --no-ff fix/minimize_ROOT

# 方式 B：压成单条提交（类似 Squash and merge，需手动提交）
git merge --squash fix/minimize_ROOT
git commit -m "fix: <简短语义化说明>"
```

*合入后，回到阶段 3 审查下一个并行分支（此时基准已是包含上一功能的最新 `main`）。*

---

### 阶段 5：主线 CI 验证（单测 → Debug APK → 真机冒烟）

所有待集成功能合入完毕（或单分支合入后需快测）且确认无其他对话写入工作区后，发给主对话执行：

```text
当前待集成 worktree 分支已合入 `main`，且无其他并行对话在修改文件。
请按以下顺序执行集成验证：

1. 预检：确认工作区无残留合并冲突标记，核对 `git status` 与近期 `git log -n 5 --oneline`。
2. 单元测试：先运行受影响模块或重点测试类（<粘贴 Review 输出的测试清单，或运行全量单元测试>）。
   - 若为跨分支合并引起的微小注册/集成问题，说明根因并在主目录修复后重跑。
   - 若为某分支功能缺陷导致失败，在 `D:\HyperEnhanced\.issues\<对应分支>\` 新建 `type: test-failure` 的 Issue，汇报日志与建议，等待我决定是在主目录直接修还是回分支返工。
3. Debug APK 打包：仅在单元测试全部通过后，执行 Debug APK 打包任务（`.\gradlew.bat assembleDebug`），并检查是否有新增 deprecated 编译告警。
4. 输出结果：汇报执行的 Gradle 命令、测试结果摘要、APK 产出路径与大小，以及本次集成过程中额外修改的文件或新建的 Issue（如有）。
```

**真机冒烟门禁（由 Owner 执行 / 配合主对话抓 logcat）：**
* 由于本项目包含 LSPosed Hook（`:entry-xposed` / `:features:*:hook`）、KernelSU Root（`:core:root` / `:platform:root-api`）、Rust Runtime 原生层（`:native-runtime`）与 Zygisk（`he-systemless-api/`），反射签名、宿主行为、SELinux/Root 权限等均无法仅靠 JVM 单测覆盖。
* **必须完成装包并真机冒烟通过后，再进入阶段 6 清理 Worktree 与归档 Issue**，避免刚删完 Worktree 复现问题又被迫重建。若真机失败，在 `D:\HyperEnhanced\.issues\<对应分支>\` 补建 `type: smoke-failure` 的 Issue 追踪修复。

---

### 阶段 6：清理 Worktree、临时分支与归档 Issue

真机冒烟验证通过后，先关闭对应 Worktree 的 AGY / IDE 窗口，再回主目录收尾：

```powershell
# Windows PowerShell（在 D:\HyperEnhanced\main 执行）
git worktree remove D:\HyperEnhanced\fix-minimize_ROOT
git branch -d fix/minimize_ROOT
git worktree list

# 归档 Issue 目录（归档前先确认无 open 单）
Select-String -Path D:\HyperEnhanced\.issues\fix-minimize_ROOT\*.md -Pattern "status: open"
Move-Item D:\HyperEnhanced\.issues\fix-minimize_ROOT D:\HyperEnhanced\.issues\archive\fix-minimize_ROOT
```

```bash
# Git Bash（等价命令）
git -C /d/HyperEnhanced/main worktree remove /d/HyperEnhanced/fix-minimize_ROOT
git -C /d/HyperEnhanced/main branch -d fix/minimize_ROOT
git -C /d/HyperEnhanced/main worktree list
grep -rn "status: open" /d/HyperEnhanced/.issues/fix-minimize_ROOT/ || true
mv /d/HyperEnhanced/.issues/fix-minimize_ROOT /d/HyperEnhanced/.issues/archive/fix-minimize_ROOT
```

*归档前若发现未处理的 `open` 单，确认是否转入 `D:\HyperEnhanced\.issues\backlog\`。*

**异常情况处理：**
* **移除 Worktree 时提示有未提交改动：** 核实是否有遗漏成果；确认无需保留后再加 `--force`（`git worktree remove --force D:\HyperEnhanced\fix-minimize_ROOT`）。
* **Windows 提示文件被占用：** 通常是 AGY 窗口、IDE 或 Gradle daemon 持有句柄，关闭对应窗口并在必要时执行 `.\gradlew.bat --stop` 后重试。
* **已手动删除文件夹：** 在主目录执行 `git worktree prune` 清理 Git 残留记录。

---

## 五、Android / Hook 与 Windows 专项避坑清单

* **跨目录沙盒权限（AGY 强隔离推荐做法）：** 实测单独用 AGY 打开子 Worktree（如 `D:\HyperEnhanced\fix-minimize_ROOT`）时，沙盒默认锁死在当前目录，导致无法访问 `D:\HyperEnhanced\main\.git\worktrees\<dir>`（所有 `git` 命令失效）以及上级 `..\.issues\`。**推荐直接保持强隔离，不要把 `main\.git` 放行给子窗口**：让子窗口专心只改代码，由工作区覆盖 `D:\HyperEnhanced` 的主对话统一代管 `git -C` 提交、Review、合并与 `.issues\` 状态回填，安全性与可控性最高。
* **防误提交敏感与大文件：** Review 阶段必查 `local.properties`、`keystore.properties`、`*.jks` / `*.keystore` / `*.p12`、`APKS/`、`references/`、`.cxx/` 与 `.issues/`。
* **磁盘空间与 daemon 争抢：** 全局 Gradle 依赖缓存可复用，但每个执行过编译的 Worktree 都会生成独立 `build\` 目录；默认仅在主目录跑全量构建，子目录最多按需跑单模块 `compileDebugKotlin`。
* **同设备 Debug APK 覆盖：** 若确需在同一台真机并存不同分支打出的 APK，可在本地调试变体临时配置 `applicationIdSuffix` 区分包名（注意勿误提交正式配置）。
* **Windows 长路径限制：** 保持 `D:\HyperEnhanced\` 层级扁平、分支与 Worktree 目录名简短。
* **原生模块隔离：** `he-systemless-api/` 涉及原生编译产物与 `.cxx/` 缓存，尽量避免多个分支并行改动。

---

## 六、高频命令速查表

| 操作目的 | PowerShell / 通用命令 |
| :--- | :--- |
| 创建新子分支 Worktree | `git -C D:\HyperEnhanced\main worktree add D:\HyperEnhanced\<dir> -b <branch> main` |
| 挂载已有分支 Worktree | `git -C D:\HyperEnhanced\main worktree add D:\HyperEnhanced\<dir> <branch>` |
| 查看全部 Worktree | `git -C D:\HyperEnhanced\main worktree list` |
| 不切目录查子工作区状态 | `git -C D:\HyperEnhanced\<dir> status` |
| 主对话代管子工作区提交 | `git -C D:\HyperEnhanced\<dir> add <files>` / `git -C D:\HyperEnhanced\<dir> commit -m "<msg>"` |
| 预检合并冲突（Git 2.38+） | `git -C D:\HyperEnhanced\main merge-tree --write-tree main <branch>` |
| 查看分支自身提交与统计 | `git -C D:\HyperEnhanced\main log main..<branch> --oneline` / `git -C D:\HyperEnhanced\main diff --stat main...<branch>` |
| 查看分支自身完整 Diff | `git -C D:\HyperEnhanced\main diff main...<branch>` |
| 单模块轻量编译检查 | `.\gradlew.bat :<module>:compileDebugKotlin` |
| 保留合并节点合入主线 | `git -C D:\HyperEnhanced\main merge --no-ff <branch>` |
| 压成单提交合入主线 | `git -C D:\HyperEnhanced\main merge --squash <branch>`（随后 `git commit`） |
| 安全移除 Worktree | `git -C D:\HyperEnhanced\main worktree remove D:\HyperEnhanced\<dir>` |
| 强行移除（丢弃未提交改动） | `git -C D:\HyperEnhanced\main worktree remove --force D:\HyperEnhanced\<dir>` |
| 清理手动误删的失效记录 | `git -C D:\HyperEnhanced\main worktree prune` |
| 删除已合并分支 | `git -C D:\HyperEnhanced\main branch -d <branch>` |
| 排查未关闭的 Issue | `Select-String -Path D:\HyperEnhanced\.issues\<dir>\*.md -Pattern "status: open"` |
