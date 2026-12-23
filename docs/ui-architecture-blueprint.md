# HyperEnhanced 未来 UI 架构蓝图

> **适用时机**：第一期仅聚焦 `.ics` 导入与课前提醒，当前界面保持简洁现状暂不改动。**从第二期新增更多系统 App 增强项（如小米时钟、日历深度增强、超级小爱新能力等）起，按本蓝图升级主界面架构。**

---

## 1. 顶部 Health / 激活状态区（LSPosed 风格）

- 始终保留 **「Hero 大圆勾水印激活卡」**（致敬 LSPosed 鼻祖配色）：
  - **已激活**：深色 `#1B3824` 深墨绿底 + `#346B45 → #142B1B` 细描边 + 鲜明翠绿大圆勾 `#30C45A`；浅色 `#E6F4EA` 淡青绿底 + `#28A745` 圆勾。
  - **部分激活**：克制深琥珀 / 淡暖金过渡态；**未激活**：退回纯中性 `HyperCeilerCard`。
  - 圆角 `20.dp`，左侧展示状态大标题（`已激活` / `部分激活` / `未激活`）、`ROOT` 与 `LSPosed` 关键状态行。

---

## 2. 主体功能列表：双视角自由来回切换

主页提供清晰的视图切换控件（带连续弹簧过渡动画 `AnimatedContent` 与触感振动 `tick()`），支持用户在以下两种分组模式间**随时来回切换**：

### 视角 A：按被 Hook 包名 / 系统 App 分组（HyperCeiler 风格）
- 顶部提供圆角药丸搜索栏，实时按应用名、包名或功能关键字过滤。
- 主列表使用大圆角白卡展示，无杂乱分割线；每行：
  - 左侧：动态读取本机真实的系统应用图标（`PackageManager.getApplicationIcon`）；
  - 中间：中文应用名 + 灰色真实包名（例如 `日历 / com.android.calendar`、`超级小爱 / com.miui.voiceassist`、`时钟 / com.android.deskclock`）；
  - 右侧：极简线条箭头 `>`。
- 点击进入该系统应用的专属二级增强页。

### 视角 B：按功能域分组（Hyper Helper 风格）
- 以功能主题为维度跨应用聚合修改项，例如：
  - `课表与日程`
  - `提醒与通知`
  - `系统净化`
  - `时钟与闹钟`
- 二级页内部按子模块分组为独立圆角卡片，卡片标题置于卡片上方小字，去噪留白，开关项右侧为原生 MIUIX Switch。

---

## 3. 二级页底部：目标应用版本与快捷重启卡

参考截图样式，在每个系统 App 或功能子模块的二级页面底部，固定提供一张「重启目标应用」卡片：
- 左侧：目标应用真实圆角图标；
- 中间：主标题（如 `重启应用商店` / `重启超级小爱` / `重启日历`）+ 两行版本对比（`已验证版本` / `已安装版本`）；
- 右侧：极简线条箭头 `>`，点击后通过 KernelSU Root 执行强停并重启目标应用（无 Root 时提示或引导手动重启）。

---

## 4. 全局视觉与交互基线（始终保持）

1. **主题配色**：MIUIX `ColorSchemeMode.System` 原生中性深浅色（禁用莫奈动态染色），仅以经典澎湃蓝（`primary`）作为克制功能强调色，全应用卡片统一采用 `HyperCeilerCard`（参考 HyperCeiler `#1FFFFFFF` 深色玻璃 / `#99FFFFFF` 极光磨砂白 / `#FFFFFFFF` 净白卡片与 `16.dp` 圆角高光描边）。
2. **底部导航**：基于 `miuix-blur-android`（`layerBackdrop` + `drawBackdrop(textureBlurEffect)`）的实时硬件毛玻璃悬浮胶囊底栏，搭配银白高光描边、磨砂滑块指示胶囊与经典澎湃蓝选中高亮。
3. **图标风格**：App 启动图标与内页通用操作图标统一采用等宽圆头**线条画（Line-Art）**矢量风格；列表里的目标系统 App 使用本机真实应用图标。
4. **触感与动效**：统一通过 `HyperMotion` / `HyperHaptics` 提供 5 种语义触感振动（`tap` / `tick` / `confirm` / `reject` / `toggle`）与可中断物理弹簧动画。
5. **全面屏防黑底大额头**：严格遵循全局规范 `android-edge-to-edge.md`——日夜双套公开 `NoActionBar` 主题、`windowLayoutInDisplayCutoutMode=always`、`AndroidManifest.xml` 显式绑定主题、每个 `ComponentActivity` 显式透明 `SystemBarStyle` 并关闭对比度保护遮罩。
