package com.hyper.enhanced.root

/**
 * 不可被任何 Feature 策略覆盖的硬性安全底线。
 *
 * 注意：此处仅允许出现框架级硬性保护常量（自身包名、system、android、com.android.systemui），
 * 严禁加入任何业务宿主包名、路径或业务 SQL。
 */
internal object RootHardSafety {

    const val SELF_PACKAGE_NAME = "com.hyper.enhanced"
    const val PUBLIC_SELF_PACKAGE_NAME = "io.github.peng2040.hyperenhanced"
    const val PKG_SYSTEM = "system"
    const val PKG_ANDROID = "android"
    const val PKG_SYSTEMUI = "com.android.systemui"

    val ALLOWED_SELF_PACKAGE_NAMES: Set<String> = setOf(
        SELF_PACKAGE_NAME,
        PUBLIC_SELF_PACKAGE_NAME
    )

    val PROTECTED_FORCE_STOP_PACKAGES: Set<String> = setOf(
        PKG_SYSTEM,
        PKG_ANDROID,
        PKG_SYSTEMUI,
        SELF_PACKAGE_NAME,
        PUBLIC_SELF_PACKAGE_NAME
    )

    val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    val PROP_NAME_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,127}$")
    val PERMISSION_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9._]{0,127}$")
    val APPOP_NAME_REGEX = Regex("^[A-Z][A-Z0-9_]{0,63}$")
    val COLUMN_NAME_REGEX = Regex("^[a-zA-Z_][a-zA-Z0-9_]{0,63}$")
    val BROADCAST_ACTION_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,191}$")
    val LOGCAT_TAG_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,47}$")

    val ALLOWED_FILE_PATH_PREFIXES: List<String> = listOf(
        "/data/data/",
        "/data/user_de/0/",
        RootShell.SYSTEM_CONFIG_ROOT
    )

    fun isSafePackageName(pkg: String): Boolean = PACKAGE_NAME_REGEX.matches(pkg)

    fun isSafeLogcatTag(tag: String): Boolean = LOGCAT_TAG_REGEX.matches(tag)

    fun isSafeAbsolutePath(path: String): Boolean {
        if (!RootShell.isValidAbsolutePath(path)) return false
        return ALLOWED_FILE_PATH_PREFIXES.any { path.startsWith(it) }
    }

    fun isSafePackageFilePath(targetPackage: String, path: String): Boolean {
        if (!isSafePackageName(targetPackage)) return false
        if (!RootShell.isValidAbsolutePath(path)) return false
        return path.startsWith("/data/data/$targetPackage/") ||
            path.startsWith("/data/user_de/0/$targetPackage/")
    }

    fun isSafeSystemPath(path: String): Boolean {
        return RootShell.isValidAbsolutePath(path) &&
            path.startsWith(RootShell.SYSTEM_CONFIG_ROOT)
    }

    fun isSafeContentUri(uri: String): Boolean {
        if (!uri.startsWith("content://")) return false
        if (uri.contains('\u0000') || uri.contains('\n') || uri.contains('\r')) return false
        if (uri.contains(' ') || uri.contains('\'') || uri.contains('"') || uri.contains(';')) return false
        if (uri.contains("..")) return false
        return true
    }

    fun isSafeAlertUriPrefix(uri: String, allowedPrefixes: Collection<String>): Boolean {
        if (allowedPrefixes.isEmpty()) return true
        return allowedPrefixes.any { uri.startsWith(it) }
    }

    fun shellQuote(value: String): String = RootShell.shellQuote(value)

    fun escapeContentBindValue(input: String): String {
        return input
            .replace("'", "")
            .replace("\"", "")
            .replace("\n", " ")
            .replace("\r", " ")
            .trim()
            .replace("\\", "\\\\")
            .replace(":", "\\:")
    }
}
