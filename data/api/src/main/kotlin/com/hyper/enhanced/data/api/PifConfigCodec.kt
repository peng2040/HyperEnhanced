package com.hyper.enhanced.data.api

import org.json.JSONObject

/**
 * PIF (`pif.prop` / `pif.json`) 纯 JVM 无损编解码与 Google 官方 Pixel Beta OTA 页面解析器。
 */
object PifConfigCodec {

    const val DEFAULT_PIF_PROP_PATH = "/data/adb/pif.prop"
    const val DEFAULT_PIF_JSON_PATH = "/data/adb/pif.json"
    const val PIF_MODULE_CUSTOM_PROP_PATH = "/data/adb/modules/playintegrityfix/custom.pif.prop"
    const val PIF_MODULE_CUSTOM_JSON_PATH = "/data/adb/modules/playintegrityfix/custom.pif.json"

    val ALLOWED_PIF_PATHS: List<String> = listOf(
        DEFAULT_PIF_PROP_PATH,
        DEFAULT_PIF_JSON_PATH,
        PIF_MODULE_CUSTOM_PROP_PATH,
        PIF_MODULE_CUSTOM_JSON_PATH
    )

    private val KNOWN_KEYS = setOf(
        "FINGERPRINT",
        "MANUFACTURER",
        "MODEL",
        "SECURITY_PATCH",
        "DEVICE_INITIAL_SDK_INT",
        "FIRST_API_LEVEL",
        "spoofBuild",
        "spoofProps",
        "spoofProvider",
        "spoofSignature",
        "spoofVendingBuild",
        "spoofVendingSdk",
        "DEBUG"
    )

    private val OTA_LINK_REGEX = Regex(
        """href\s*=\s*['"]((?:https://developer\.android\.com)?/about/versions/\d+/download-ota[^'"]*)['"]""",
        RegexOption.IGNORE_CASE
    )
    private val DEVICE_ROW_REGEX = Regex(
        """<tr[^>]*>\s*<td[^>]*>(.*?)</td>\s*<td[^>]*>.*?<a[^>]+href\s*=\s*['"][^'"]*?([a-z0-9_]+)-ota-([a-z0-9._-]+)-([a-f0-9]+)\.zip['"][^>]*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val DEVICE_ROW_FALLBACK_REGEX = Regex(
        """([a-z0-9]+)_beta-ota-([a-z0-9._-]+)-([a-f0-9]+)\.zip""",
        RegexOption.IGNORE_CASE
    )
    private val SECURITY_PATCH_REGEX = Regex(
        """(?:Security\s+patch\s+level|security\s+patch)[^0-9]{0,40}(\d{4}-\d{2}-\d{2})""",
        RegexOption.IGNORE_CASE
    )
    private val MONTH_YEAR_REGEX = Regex(
        """\b(January|February|March|April|May|June|July|August|September|October|November|December)\s+(20\d{2})\b""",
        RegexOption.IGNORE_CASE
    )
    private val CHANNEL_REGEX = Regex(
        """\b(Android\s+\d+\s+(?:QPR\d+\s+)?(?:Beta|Canary|Developer\s+Preview)\s*[\d.]*)\b""",
        RegexOption.IGNORE_CASE
    )

    private val MONTH_TO_NUM = mapOf(
        "january" to "01",
        "february" to "02",
        "march" to "03",
        "april" to "04",
        "may" to "05",
        "june" to "06",
        "july" to "07",
        "august" to "08",
        "september" to "09",
        "october" to "10",
        "november" to "11",
        "december" to "12"
    )

    fun formatForPath(path: String): PifFormat =
        if (path.trim().endsWith(".json", ignoreCase = true)) PifFormat.JSON else PifFormat.PROP

    fun parseAuto(raw: String): Result<Pair<PifFormat, PifConfigModel>> = runCatching {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "PIF 配置内容为空" }
        if (trimmed.startsWith("{")) {
            PifFormat.JSON to parseJson(trimmed)
        } else {
            PifFormat.PROP to parseProp(trimmed)
        }
    }

    private fun parseProp(raw: String): PifConfigModel {
        val kv = linkedMapOf<String, String>()
        for (line in raw.lineSequence()) {
            val t = line.trim()
            if (t.isEmpty() || t.startsWith("#") || t.startsWith("//")) continue
            val eqIdx = t.indexOf('=')
            if (eqIdx <= 0) continue
            val key = t.substring(0, eqIdx).trim()
            val value = t.substring(eqIdx + 1).trim()
            if (key.isNotEmpty()) {
                kv[key] = value
            }
        }
        require(kv.isNotEmpty()) { "未识别到有效的 PIF 键值对" }
        return fromKeyValues(kv)
    }

    private fun parseJson(raw: String): PifConfigModel {
        val obj = JSONObject(raw)
        val kv = linkedMapOf<String, String>()
        for (key in obj.keys()) {
            val value = obj.opt(key)
            if (value != null && value !== JSONObject.NULL) {
                kv[key] = value.toString()
            }
        }
        return fromKeyValues(kv)
    }

    private fun fromKeyValues(kv: Map<String, String>): PifConfigModel {
        val extra = linkedMapOf<String, String>()
        for ((k, v) in kv) {
            if (k !in KNOWN_KEYS) {
                extra[k] = v
            }
        }
        val initialSdk = kv["DEVICE_INITIAL_SDK_INT"] ?: kv["FIRST_API_LEVEL"].orEmpty()
        return PifConfigModel(
            fingerprint = kv["FINGERPRINT"].orEmpty(),
            manufacturer = kv["MANUFACTURER"] ?: "Google",
            model = kv["MODEL"].orEmpty(),
            securityPatch = kv["SECURITY_PATCH"].orEmpty(),
            deviceInitialSdkInt = initialSdk,
            spoofBuild = kv["spoofBuild"].toBoolOrDefault(true),
            spoofProps = kv["spoofProps"].toBoolOrDefault(true),
            spoofProvider = kv["spoofProvider"].toBoolOrDefault(false),
            spoofSignature = kv["spoofSignature"].toBoolOrDefault(false),
            spoofVendingBuild = kv["spoofVendingBuild"].toBoolOrDefault(true),
            spoofVendingSdk = kv["spoofVendingSdk"].toBoolOrDefault(true),
            debug = kv["DEBUG"].toBoolOrDefault(false),
            extraFields = extra
        )
    }

    fun encode(model: PifConfigModel, format: PifFormat): String {
        return when (format) {
            PifFormat.PROP -> encodeProp(model)
            PifFormat.JSON -> encodeJson(model)
        }
    }

    private fun sanitizePropValue(value: String): String =
        value.replace("\r", "").replace("\n", "").trim()

    private fun encodeProp(model: PifConfigModel): String = buildString {
        appendLine("FINGERPRINT=${sanitizePropValue(model.fingerprint)}")
        appendLine("MANUFACTURER=${sanitizePropValue(model.manufacturer).ifEmpty { "Google" }}")
        appendLine("MODEL=${sanitizePropValue(model.model)}")
        if (model.securityPatch.isNotBlank()) {
            appendLine("SECURITY_PATCH=${sanitizePropValue(model.securityPatch)}")
        }
        if (model.deviceInitialSdkInt.isNotBlank()) {
            appendLine("DEVICE_INITIAL_SDK_INT=${sanitizePropValue(model.deviceInitialSdkInt)}")
        }
        for ((k, v) in model.extraFields) {
            val safeKey = sanitizePropValue(k)
            if (safeKey.isNotBlank() && safeKey !in KNOWN_KEYS) {
                appendLine("$safeKey=${sanitizePropValue(v)}")
            }
        }
        appendLine("spoofBuild=${model.spoofBuild}")
        appendLine("spoofProps=${model.spoofProps}")
        appendLine("spoofProvider=${model.spoofProvider}")
        appendLine("spoofSignature=${model.spoofSignature}")
        appendLine("spoofVendingBuild=${model.spoofVendingBuild}")
        appendLine("spoofVendingSdk=${model.spoofVendingSdk}")
        append("DEBUG=${model.debug}")
    }

    private fun encodeJson(model: PifConfigModel): String {
        val obj = JSONObject()
        obj.put("FINGERPRINT", model.fingerprint.trim())
        obj.put("MANUFACTURER", model.manufacturer.trim().ifEmpty { "Google" })
        obj.put("MODEL", model.model.trim())
        if (model.securityPatch.isNotBlank()) {
            obj.put("SECURITY_PATCH", model.securityPatch.trim())
        }
        if (model.deviceInitialSdkInt.isNotBlank()) {
            obj.put("DEVICE_INITIAL_SDK_INT", model.deviceInitialSdkInt.trim())
        }
        for ((k, v) in model.extraFields) {
            if (k.isNotBlank() && k !in KNOWN_KEYS) {
                obj.put(k, v)
            }
        }
        obj.put("spoofBuild", model.spoofBuild)
        obj.put("spoofProps", model.spoofProps)
        obj.put("spoofProvider", model.spoofProvider)
        obj.put("spoofSignature", model.spoofSignature)
        obj.put("spoofVendingBuild", model.spoofVendingBuild)
        obj.put("spoofVendingSdk", model.spoofVendingSdk)
        obj.put("DEBUG", model.debug)
        return obj.toString(2)
    }

    /**
     * 仅更新指纹与机型元数据，不覆写用户当前的 `spoof*` 与 `DEBUG` 偏好开关。
     */
    fun applyFingerprintCandidate(
        current: PifConfigModel,
        candidate: PixelBetaCandidate
    ): PifConfigModel = current.copy(
        fingerprint = candidate.fingerprint,
        manufacturer = "Google",
        model = candidate.model,
        securityPatch = candidate.securityPatch.ifBlank { current.securityPatch }
    )

    /**
     * 从 `https://developer.android.com/about/versions` 页面 HTML 中提取最新 `download-ota` 子路径。
     */
    fun extractLatestBetaOtaPagePath(versionsHtml: String): String? {
        val matches = OTA_LINK_REGEX.findAll(versionsHtml)
            .map { it.groupValues[1] }
            .distinct()
            .toList()
        if (matches.isEmpty()) return null
        return matches.maxByOrNull { path ->
            Regex("""/versions/(\d+)/""").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        }
    }

    /**
     * 解析 Google 官方 `download-ota` 页面 HTML，提取最新 Pixel Beta / Canary 候选指纹。
     */
    fun parseGoogleBetaOtaHtml(otaHtml: String): List<PixelBetaCandidate> {
        val channelLabel = CHANNEL_REGEX.find(otaHtml)?.groupValues?.get(1)
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?: "Pixel Beta"

        val securityPatch = SECURITY_PATCH_REGEX.find(otaHtml)?.groupValues?.get(1)
            ?: MONTH_YEAR_REGEX.find(otaHtml)?.let { m ->
                val month = MONTH_TO_NUM[m.groupValues[1].lowercase()] ?: return@let ""
                "${m.groupValues[2]}-$month-05"
            }.orEmpty()

        val releaseTag = when {
            channelLabel.contains("Canary", ignoreCase = true) -> "CANARY"
            else -> Regex("""Android\s+(\d+)""", RegexOption.IGNORE_CASE)
                .find(otaHtml)?.groupValues?.get(1) ?: "CANARY"
        }

        val candidates = linkedMapOf<String, PixelBetaCandidate>()
        for (m in DEVICE_ROW_REGEX.findAll(otaHtml)) {
            val rawModel = m.groupValues[1].replace(Regex("<[^>]+>"), "").trim()
            val product = m.groupValues[2].trim().lowercase()
            val buildRaw = m.groupValues[3].trim()
            val device = product.removeSuffix("_beta")
            if (device.isEmpty() || buildRaw.isEmpty()) continue
            val (buildId, incremental) = splitBuildIdAndIncremental(buildRaw)
            val fp = "google/$product/$device:$releaseTag/$buildId/$incremental:user/release-keys"
            candidates[device] = PixelBetaCandidate(
                model = rawModel.ifBlank { device.replaceFirstChar { it.uppercase() } },
                device = device,
                product = product,
                buildId = buildId,
                fingerprint = fp,
                securityPatch = securityPatch,
                channelLabel = channelLabel
            )
        }

        if (candidates.isEmpty()) {
            for (m in DEVICE_ROW_FALLBACK_REGEX.findAll(otaHtml)) {
                val device = m.groupValues[1].trim().lowercase()
                val product = "${device}_beta"
                val buildRaw = m.groupValues[2].trim()
                val (buildId, incremental) = splitBuildIdAndIncremental(buildRaw)
                val fp = "google/$product/$device:$releaseTag/$buildId/$incremental:user/release-keys"
                candidates.putIfAbsent(
                    device,
                    PixelBetaCandidate(
                        model = "",
                        device = device,
                        product = product,
                        buildId = buildId,
                        fingerprint = fp,
                        securityPatch = securityPatch,
                        channelLabel = channelLabel
                    )
                )
            }
        }

        return candidates.values.toList()
    }

    private fun splitBuildIdAndIncremental(raw: String): Pair<String, String> {
        val parts = raw.split('-')
        return if (parts.size >= 2) {
            parts.first() to parts.last()
        } else {
            raw to raw
        }
    }

    private fun String?.toBoolOrDefault(default: Boolean): Boolean {
        val v = this?.trim()?.lowercase() ?: return default
        return when (v) {
            "true", "1", "yes", "on" -> true
            "false", "0", "no", "off" -> false
            else -> default
        }
    }
}
