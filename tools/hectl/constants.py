# SPDX-License-Identifier: GPL-3.0-or-later
"""Single source of truth constants aligned with HyperEnhanced Android modules."""

from __future__ import annotations

import re
from dataclasses import dataclass
from typing import Dict, List, Optional, Tuple

SELF_PACKAGE = "com.hyper.enhanced"
PROVIDER_URI = "content://com.hyper.enhanced.debug"
DEFAULT_AUDIT_SOURCE = "hectl-pc"

SYSTEM_CONFIG_DIR = "/data/system/hyper_enhanced"
SYSTEM_HOOK_CONFIG_PATH = f"{SYSTEM_CONFIG_DIR}/hook_config.json"
SYSTEMLESS_API_DIR = f"{SYSTEM_CONFIG_DIR}/systemless_api"
SYSTEMLESS_MOUNTS_DIR = f"{SYSTEMLESS_API_DIR}/mounts.d"
SYSTEMLESS_MOUNT_STATUS_PATH = f"{SYSTEMLESS_API_DIR}/mount_status.json"
ZYGISK_STATUS_PATH = f"{SYSTEM_CONFIG_DIR}/zygisk_status.json"
ZYGISK_DISABLE_PATH = f"{SYSTEM_CONFIG_DIR}/zygisk_disable"
LSPOSED_LOG_DIR = "/data/adb/lspd/log"

FORBIDDEN_COMMANDS = frozenset({"exec", "shell", "sh", "su", "cmd", "eval", "raw"})

PROTECTED_PACKAGES = frozenset({
    "system",
    "android",
    "com.android.systemui",
    SELF_PACKAGE,
})

# Keep strictly in sync with DiagnosticsLogWhitelist.kt
ALLOWED_LOGCAT_TAGS: Tuple[str, ...] = (
    "HyperEnhanced",
    "RootGateway",
    "DebugAction",
    "CLI",
    "Calendar",
    "XiaoAi",
    "DeskClock",
    "Passkey",
    "Native",
    "SystemUI",
    "Zygisk",
    "CoolApk",
    "Bilibili",
    "SuperLyric",
    "Fanqie",
    "SystemTweaks",
)
ALLOWED_LOGCAT_TAG_SET = frozenset(ALLOWED_LOGCAT_TAGS)
ALLOWED_LOGCAT_LEVELS = frozenset({"V", "D", "I", "W", "E", "F", "S"})
ALLOWED_HOST_VERBOSE = frozenset({"off", "false", "0", "30m", "2h"})

PACKAGE_NAME_RE = re.compile(r"^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$")
UNIT_ID_RE = re.compile(r"^[A-Za-z0-9_.:-]{1,96}$")
DATE_ISO_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")

DE_CONFIG_HOSTS = frozenset({
    "com.android.systemui",
    "com.android.settings",
    "com.miui.securitycenter",
    "com.miui.home",
})

CORE_HOSTS: Tuple[Tuple[str, str], ...] = (
    ("system", "系统框架"),
    ("com.android.systemui", "系统界面"),
    ("com.miui.home", "系统桌面"),
    ("com.android.calendar", "日历"),
    ("com.miui.voiceassist", "超级小爱"),
    ("com.android.deskclock", "时钟"),
    ("com.android.settings", "系统设置"),
    ("com.miui.securitycenter", "手机管家"),
    ("com.xiaomi.scanner", "扫一扫"),
    ("com.android.contacts", "通讯录与拨号"),
    ("com.dragon.read", "番茄免费小说"),
    ("com.coolapk.market", "酷安"),
    ("tv.danmaku.bili", "哔哩哔哩"),
)

HOST_DISPLAY_NAMES: Dict[str, str] = dict(CORE_HOSTS)
CONFIG_SYNC_HOSTS: Tuple[str, ...] = tuple(
    pkg for pkg, _ in CORE_HOSTS if pkg != "system"
)

NEW_SMOKE_HOSTS: Tuple[str, ...] = ("com.coolapk.market", "tv.danmaku.bili")
CORE_SMOKE_HOSTS: Tuple[str, ...] = (
    "com.android.calendar",
    "com.miui.voiceassist",
    "com.android.deskclock",
    "com.dragon.read",
)

STANDALONE_CONFLICT_PACKAGES: Tuple[str, ...] = (
    "io.github.howard20181.hyperpasskey",
    "com.hchen.superlyric",
    "dev.lackluster.mihelper",
    "dev.operit.fanqiehook",
    "io.github.yylsping.coolapkpurifier",
    "com.Bilibili_Innocent_Lab.xposedmodule",
    "io.github.fesht377.biliads",
    "me.iacn.biliroaming",
)

SMOKE_CACHE_PATHS: Dict[str, Tuple[str, ...]] = {
    "com.coolapk.market": (
        "/data/user/0/com.coolapk.market/files/coolapk_purifier_resolver_cache.json",
    ),
    "tv.danmaku.bili": (
        "/data/user/0/tv.danmaku.bili/files/bilibili_purifier_cache.json",
    ),
}

CHANNEL_APK_MAP: Dict[str, Tuple[str, str]] = {
    "private": ("HyperEnhanced-private-stable.apk", ":app:assemblePrivateStable"),
    "debug": ("HyperEnhanced-debug.apk", ":app:assembleDebug"),
    "public": ("HyperEnhanced-public-stable.apk", ":app:assemblePublicStable"),
}


@dataclass(frozen=True)
class HealthProbeSpec:
    package_name: str
    unit_id: str
    health_key: str
    ce_path: str
    de_path: Optional[str] = None


# Keep aligned with AppCompositionRoot.allHealthProbes
HEALTH_PROBES: Tuple[HealthProbeSpec, ...] = (
    HealthProbeSpec("system", "passkey_system", "system", f"{SYSTEM_CONFIG_DIR}/hook_status.json"),
    HealthProbeSpec("system", "superlyric_system", "superlyric:system", f"{SYSTEM_CONFIG_DIR}/superlyric_status.json"),
    HealthProbeSpec("system", "media_volume_steps_system", "system:media_volume", f"{SYSTEM_CONFIG_DIR}/media_volume_steps_status.json"),
    HealthProbeSpec(
        "com.android.systemui",
        "media_volume_steps_systemui",
        "systemui:media_volume",
        "/data/data/com.android.systemui/files/hyper_enhanced_media_volume_status.json",
        "/data/user_de/0/com.android.systemui/files/hyper_enhanced_media_volume_status.json",
    ),
    HealthProbeSpec(
        "com.android.systemui",
        "systemui_icons",
        "systemui:icons",
        "/data/data/com.android.systemui/files/hyper_enhanced_status_systemui_icons.json",
        "/data/user_de/0/com.android.systemui/files/hyper_enhanced_status_systemui_icons.json",
    ),
    HealthProbeSpec(
        "com.miui.home",
        "miui_home",
        "com.miui.home",
        "/data/data/com.miui.home/files/hyper_enhanced_hook_status.json",
        "/data/user_de/0/com.miui.home/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.android.calendar",
        "calendar_settings",
        "com.android.calendar",
        "/data/data/com.android.calendar/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.miui.voiceassist",
        "xiaoai_schedule_and_music",
        "com.miui.voiceassist",
        "/data/data/com.miui.voiceassist/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.android.deskclock",
        "deskclock_alarm",
        "com.android.deskclock",
        "/data/data/com.android.deskclock/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.android.settings",
        "passkey_settings",
        "com.android.settings",
        "/data/data/com.android.settings/files/hyper_enhanced_hook_status.json",
        "/data/user_de/0/com.android.settings/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.android.settings",
        "settings_google_entry",
        "settings:google",
        "/data/data/com.android.settings/files/hyper_enhanced_settings_status.json",
        "/data/user_de/0/com.android.settings/files/hyper_enhanced_settings_status.json",
    ),
    HealthProbeSpec(
        "com.miui.securitycenter",
        "passkey_security_center",
        "com.miui.securitycenter",
        "/data/data/com.miui.securitycenter/files/hyper_enhanced_hook_status.json",
        "/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.miui.securitycenter",
        "securitycenter_network_assistant",
        "securitycenter:traffic",
        "/data/data/com.miui.securitycenter/files/hyper_enhanced_sec_traffic_status.json",
        "/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_sec_traffic_status.json",
    ),
    HealthProbeSpec(
        "com.xiaomi.scanner",
        "passkey_scanner",
        "com.xiaomi.scanner",
        "/data/data/com.xiaomi.scanner/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.android.contacts",
        "contacts_adblock",
        "com.android.contacts",
        "/data/data/com.android.contacts/files/hyper_enhanced_hook_status.json",
        "/data/user_de/0/com.android.contacts/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.android.contacts",
        "contacts_offline",
        "contacts:offline",
        "/data/data/com.android.contacts/files/hyper_enhanced_contacts_offline_status.json",
        "/data/user_de/0/com.android.contacts/files/hyper_enhanced_contacts_offline_status.json",
    ),
    HealthProbeSpec(
        "com.dragon.read",
        "fanqie_reader",
        "com.dragon.read",
        "/data/data/com.dragon.read/files/hyper_enhanced_hook_status.json",
    ),
    HealthProbeSpec(
        "com.coolapk.market",
        "coolapk_purifier",
        "com.coolapk.market",
        "/data/data/com.coolapk.market/files/hyper_enhanced_status_coolapk_purifier.json",
    ),
    HealthProbeSpec(
        "tv.danmaku.bili",
        "bilibili_purifier",
        "tv.danmaku.bili",
        "/data/data/tv.danmaku.bili/files/hyper_enhanced_status_bilibili_purifier.json",
    ),
)

PROBES_BY_PACKAGE: Dict[str, List[HealthProbeSpec]] = {}
for _p in HEALTH_PROBES:
    PROBES_BY_PACKAGE.setdefault(_p.package_name, []).append(_p)
