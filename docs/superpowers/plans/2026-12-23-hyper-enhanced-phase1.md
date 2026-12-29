# HyperEnhanced Phase 1 Implementation Plan

> **[历史归档]** 本文档为 2026-12-23 早期阶段设计/实施记录，其中旧模块名与接口已被当前五层单向依赖架构取代。现行规范请以 [feature-development-spec.md](../../feature-development-spec.md) 与 [README.md](../../../README.md) 为准。

> **For agentic workers:** Implementing directly in this session with TDD for pure logic (`core-ics`, `feature-xiaoai` serializer, `feature-reminder` scheduler) and full Gradle + ADB verification on the connected HyperOS 4 device.

**Goal:** Build `HyperEnhanced` (`com.hyper.enhanced`), a KernelSU + LSPosed + MIUIX HyperOS 4 enhancement module supporting bidirectional `.ics` import into Xiaomi Calendar and Super XiaoAi Course Schedule, dual-insurance pre-class reminders, and a cohesive line-art icon system.

**Architecture:** Multi-module Gradle project (`core-ics`, `core-root`, `core-hook`, `feature-calendar`, `feature-xiaoai`, `feature-reminder`, `app`) reusing the proven AGP 9.0.1 / Kotlin 2.5.0 / Compose / MIUIX 0.9.5-rc05 / libxposed 102 / libsu 6.0.0 toolchain. Pure RFC 5545 parsing and course-schedule mapping live in JVM module `core-ics` for fast unit testing; Android adapters handle `CalendarContract`, KernelSU root persistence + `com.miui.voiceassist` `CourseBeanEntity` injection + LSPosed widget refresh hooks, and `AlarmManager` exact pre-class reminders.

**Tech Stack:** Kotlin 2.5.0, AGP 9.0.1, Jetpack Compose, MIUIX 0.9.5-rc05, libxposed 102.0.0, libsu 6.0.0, kotlinx.serialization, JUnit 4.

**Spec:** [2026-12-23-hyper-enhanced-phase1-design.md](file:///d:/HyperEnhanced/docs/superpowers/specs/2026-12-23-hyper-enhanced-phase1-design.md)

## Global Constraints

- Min SDK 34, Compile/Target SDK 36, Java 21 toolchain (matching HyperOS 4 / Android 17 runtime compatibility).
- Zero network permissions (`INTERNET` must NOT be declared in `AndroidManifest.xml`).
- All UI screens use MIUIX (`top.yukonga.miuix.kmp.*`) components; launcher icon and in-app icons use consistent stroke line-art style.
- Never overwrite or delete non-module Xiaomi Calendar events during replace/update (`CUSTOM_APP_PACKAGE = "com.hyper.enhanced"` + `UID_2445`).
- Super XiaoAi Course Schedule JSON strictly conforms to real HyperOS 4 `com.miui.voiceassist.data.entities.CourseBeanEntity` fields (`code`, `data.courses`, `data.setting`, `data.info`, `SectionsEntity`).

## Review Focus

1. **Folded lines & escaped characters in `.ics`**: RFC 5545 line folding (`\r\n ` or `\r\n\t`) and escaped `\n`, `\,`, `\;` in `SUMMARY`/`LOCATION`/`DESCRIPTION` must unfold cleanly without corrupting Chinese course names or rooms.
2. **Timezone & biweekly `RRULE` + `EXDATE`**: `DTSTART;TZID=Asia/Shanghai:...`, UTC `Z` timestamps, `INTERVAL=2` (单双周), `COUNT`/`UNTIL`, and `EXDATE` exclusions must expand to exact local occurrences.
3. **Idempotent re-import deduplication**: Re-importing an updated `.ics` with `REPLACE_BY_UID_OR_SOURCE` updates/replaces previous module-imported entries without duplicating events or deleting unrelated personal calendar events.
4. **Reminder scheduling edge cases**: Past classes are skipped; next upcoming class within future window is scheduled via `AlarmManager` exact alarm; boot/timezone change re-schedules accurately.
5. **External `.ics` intent handling**: Opening `.ics` via `content://` URI from File Manager / WeChat / QQ (`ACTION_VIEW` & `ACTION_SEND`) reads the stream safely without requiring legacy storage permissions.

---

### Task 1: Multi-module Gradle Scaffold & Line-Art Launcher Icon

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`
- Copy: `gradle/wrapper/*`, `gradlew`, `gradlew.bat`, `third_party/local-maven/*` (from `d:\HyperPhotoGuard`)
- Create: `core-ics/build.gradle.kts`, `core-root/build.gradle.kts`, `core-hook/build.gradle.kts`, `feature-calendar/build.gradle.kts`, `feature-xiaoai/build.gradle.kts`, `feature-reminder/build.gradle.kts`, `app/build.gradle.kts`
- Create: `app/src/main/res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml`

- [ ] Copy Gradle wrapper & local-maven, create root & module Gradle files.
- [ ] Create minimalist line-art adaptive launcher icon (calendar grid + subtle course pulse/sparkle in crisp equal-width strokes).
- [ ] Verify `:core-ics:test` / Gradle project configuration succeeds.

### Task 2: RFC 5545 `.ics` Parser & Course Schedule Inference (`core-ics`)

**Files:**
- Create: `core-ics/src/main/kotlin/com/hyper/enhanced/ics/IcsModels.kt`
- Create: `core-ics/src/main/kotlin/com/hyper/enhanced/ics/IcsParser.kt`
- Create: `core-ics/src/main/kotlin/com/hyper/enhanced/ics/CourseScheduleMapper.kt`
- Test: `core-ics/src/test/kotlin/com/hyper/enhanced/ics/IcsParserTest.kt`
- Test: `core-ics/src/test/kotlin/com/hyper/enhanced/ics/CourseScheduleMapperTest.kt`

- [ ] Write unit tests covering line folding, escaped chars, `TZID`/`UTC`, `RRULE` weekly & biweekly (`INTERVAL=2`), `EXDATE`, teacher/location extraction, and `CourseSchedule` inference.
- [ ] Implement `IcsParser` and `CourseScheduleMapper`.
- [ ] Run `:core-ics:test` and confirm all tests pass.

### Task 3: KernelSU Root Bridge & Environment Diagnostics (`core-root`)

**Files:**
- Create: `core-root/src/main/kotlin/com/hyper/enhanced/root/RootShell.kt`
- Create: `core-root/src/main/kotlin/com/hyper/enhanced/root/HyperOsEnvironment.kt`

- [ ] Implement `libsu`-backed `RootShell` (with safe file write + UID/chown preservation, `pm grant` permission helper, `am broadcast` helper, and device/KernelSU/LSPosed diagnostics).

### Task 4: Xiaomi Calendar Adapter (`feature-calendar`)

**Files:**
- Create: `feature-calendar/src/main/kotlin/com/hyper/enhanced/calendar/CalendarImporter.kt`
- Create: `feature-calendar/src/main/kotlin/com/hyper/enhanced/calendar/CalendarModels.kt`

- [ ] Implement `CalendarImporter`: discover writable Xiaomi/local calendars, support `REPLACE_BY_UID_OR_SOURCE` (scoped strictly to `CUSTOM_APP_PACKAGE = "com.hyper.enhanced"` or matching `UID_2445`) vs `APPEND`, write `Events` (`RRULE` or expanded instances) + `Reminders` (`METHOD_ALERT`).

### Task 5: Super XiaoAi Course Schedule Adapter & LSPosed Hook (`feature-xiaoai` & `core-hook`)

**Files:**
- Create: `feature-xiaoai/src/main/kotlin/com/hyper/enhanced/xiaoai/XiaoAiCourseModels.kt`
- Create: `feature-xiaoai/src/main/kotlin/com/hyper/enhanced/xiaoai/XiaoAiCourseExporter.kt`
- Create: `feature-xiaoai/src/main/kotlin/com/hyper/enhanced/xiaoai/XiaoAiCourseImporter.kt`
- Create: `core-hook/src/main/kotlin/com/hyper/enhanced/hook/HyperEnhancedHookEntry.kt`
- Create: `core-hook/src/main/kotlin/com/hyper/enhanced/hook/XiaoAiCourseHook.kt`
- Create: `core-hook/src/main/kotlin/com/hyper/enhanced/hook/CalendarHook.kt`
- Test: `feature-xiaoai/src/test/kotlin/com/hyper/enhanced/xiaoai/XiaoAiCourseExporterTest.kt`

- [ ] Write unit tests verifying `XiaoAiCourseExporter` outputs valid `CourseBeanEntity` JSON matching `com.miui.voiceassist` fields (`code=0`, `data.courses`, `data.setting.sectionTimes`, `data.info`).
- [ ] Implement `XiaoAiCourseImporter` (Root write to `/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json` + ownership fix + `UPDATE_COURSE_DATA` & `timeTableWidget.refresh` broadcasts).
- [ ] Implement `libxposed 102` entry (`HyperEnhancedHookEntry`) & `XiaoAiCourseHook` to inject/serve local `.ics` `CourseBeanEntity` into `com.miui.voiceassist` timetable widgets/receivers cleanly.

### Task 6: Dual-Insurance Pre-Class Reminder Engine (`feature-reminder`)

**Files:**
- Create: `feature-reminder/src/main/kotlin/com/hyper/enhanced/reminder/ReminderModels.kt`
- Create: `feature-reminder/src/main/kotlin/com/hyper/enhanced/reminder/ReminderStore.kt`
- Create: `feature-reminder/src/main/kotlin/com/hyper/enhanced/reminder/ClassReminderScheduler.kt`
- Create: `feature-reminder/src/main/kotlin/com/hyper/enhanced/reminder/ClassReminderReceiver.kt`
- Create: `feature-reminder/src/main/kotlin/com/hyper/enhanced/reminder/ReminderNotifier.kt`
- Test: `feature-reminder/src/test/kotlin/com/hyper/enhanced/reminder/ReminderScheduleLogicTest.kt`

- [ ] Write unit tests for next-occurrence selection, lead-time calculation, and past-event filtering.
- [ ] Implement `AlarmManager` exact scheduling, high-priority notification channel + rich pre-class notification, and `BOOT_COMPLETED`/`TIME_SET`/`TIMEZONE_CHANGED` rescheduling.

### Task 7: MIUIX Host App, Line-Art Icons & Bidirectional `.ics` Import (`app`)

**Files:**
- Create: `app/src/main/AndroidManifest.xml`, `app/src/main/resources/META-INF/xposed/*`
- Create: `app/src/main/kotlin/com/hyper/enhanced/HyperEnhancedApp.kt`
- Create: `app/src/main/kotlin/com/hyper/enhanced/MainActivity.kt`
- Create: `app/src/main/kotlin/com/hyper/enhanced/IcsImportActivity.kt`
- Create: `app/src/main/kotlin/com/hyper/enhanced/ui/icons/LineArtIcons.kt`
- Create: `app/src/main/kotlin/com/hyper/enhanced/ui/HyperEnhancedRoot.kt`
- Create: `app/src/main/kotlin/com/hyper/enhanced/ui/ImportPreviewSheet.kt`
- Create: `app/src/main/kotlin/com/hyper/enhanced/ui/ScheduleReminderScreen.kt`
- Create: `app/src/main/kotlin/com/hyper/enhanced/ui/SettingsScreen.kt`
- Create: `app/src/main/kotlin/com/hyper/enhanced/data/HyperEnhancedRepository.kt`

- [ ] Build full MIUIX UI with 3 tabs (概览导入 / 课表与提醒 / 模块设置), external `.ics` `ACTION_VIEW`/`ACTION_SEND` import screen, line-art vector icon library, and KernelSU one-tap permission grant.
- [ ] Run full unit test suite + `:app:assembleDebug`.
- [ ] Install APK on connected HyperOS 4 device via ADB, push a sample university `.ics`, and verify parsing, Xiaomi Calendar import, XiaoAi Course export, and pre-class reminder notification!
