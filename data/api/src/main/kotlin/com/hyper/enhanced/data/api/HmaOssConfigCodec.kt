package com.hyper.enhanced.data.api

import org.json.JSONArray
import org.json.JSONObject

/**
 * HMA-OSS 设置 JSON 无损编解码、合并与预设聚合工具（纯 JVM，基于仓库既有 `org.json`）。
 */
object HmaOssConfigCodec {

    const val PACKAGE_HMA_OSS = "org.frknkrc44.hma_oss"

    /** 一键推荐加入隐藏模板的默认预设分类。 */
    val DEFAULT_RECOMMENDED_CATEGORIES: Set<String> = linkedSetOf(
        "root_apps",
        "xposed",
        "shizuku_dhizuku",
        "sus_apps"
    )

    val CATEGORY_LABELS: Map<String, String> = linkedMapOf(
        "root_apps" to "Root 管理器",
        "xposed" to "Xposed / LSPosed 模块",
        "shizuku_dhizuku" to "Shizuku / Dhizuku",
        "sus_apps" to "敏感调试工具",
        "detector_apps" to "环境检测应用",
        "custom_rom" to "自定义系统组件",
        "accessibility_apps" to "无障碍服务应用"
    )

    fun parseConfig(rawJson: String): Result<HmaOssConfigModel> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "配置 JSON 为空" }
        val root = JSONObject(trimmed)

        val templatesObj = root.optJSONObject("templates")
        val templates = linkedMapOf<String, HmaOssTemplate>()
        if (templatesObj != null) {
            for (key in templatesObj.keys().asSequence().sorted()) {
                val tObj = templatesObj.optJSONObject(key) ?: continue
                templates[key] = HmaOssTemplate(
                    isWhitelist = tObj.optBoolean("isWhitelist", false),
                    appList = tObj.optJSONArray("appList").toDistinctStringList()
                )
            }
        }

        val scopeObj = root.optJSONObject("scope")
        val scope = linkedMapOf<String, HmaOssScopeEntry>()
        if (scopeObj != null) {
            for (pkg in scopeObj.keys().asSequence().sorted()) {
                val sObj = scopeObj.optJSONObject(pkg) ?: continue
                scope[pkg] = HmaOssScopeEntry(
                    useWhitelist = sObj.optBoolean("useWhitelist", false),
                    excludeSystemApps = sObj.optBoolean("excludeSystemApps", true),
                    hideInstallationSource = sObj.optBoolean("hideInstallationSource", false),
                    hideSystemInstallationSource = sObj.optBoolean("hideSystemInstallationSource", false),
                    excludeTargetInstallationSource = sObj.optBoolean("excludeTargetInstallationSource", false),
                    invertActivityLaunchProtection = sObj.optBoolean("invertActivityLaunchProtection", false),
                    excludeVoldIsolation = sObj.optBoolean("excludeVoldIsolation", false),
                    applyTemplates = sObj.optJSONArray("applyTemplates").toDistinctStringList(),
                    applyPresets = sObj.optJSONArray("applyPresets").toDistinctStringList(),
                    extraAppList = sObj.optJSONArray("extraAppList").toDistinctStringList(),
                    extraOppositeAppList = sObj.optJSONArray("extraOppositeAppList").toDistinctStringList()
                )
            }
        }

        HmaOssConfigModel(
            configVersion = root.optInt("configVersion", HmaOssConfigModel.DEFAULT_CONFIG_VERSION),
            detailLog = root.optBoolean("detailLog", false),
            errorOnlyLog = root.optBoolean("errorOnlyLog", false),
            maxLogSize = root.optInt("maxLogSize", HmaOssConfigModel.DEFAULT_MAX_LOG_SIZE_KB).coerceIn(64, 16384),
            forceMountData = root.optBoolean("forceMountData", true),
            disableActivityLaunchProtection = root.optBoolean("disableActivityLaunchProtection", false),
            altAppDataIsolation = root.optBoolean("altAppDataIsolation", false),
            altVoldAppDataIsolation = root.optBoolean("altVoldAppDataIsolation", false),
            skipSystemAppDataIsolation = root.optBoolean("skipSystemAppDataIsolation", true),
            templates = templates,
            scope = scope,
            rawJson = trimmed
        )
    }

    /**
     * 无损编码回 HMA-OSS `config.json`。
     * 当 [model.rawJson] 是合法 JSON 对象时，以其为基底仅覆盖已管理字段，
     * 完整保留 `settingsTemplates`、`disabledHooks`、`defaultConfig`、`extraSettings` 等高级字段。
     */
    fun encodeConfig(model: HmaOssConfigModel): String {
        val baseRoot = runCatching {
            if (model.rawJson.isNotBlank()) JSONObject(model.rawJson) else null
        }.getOrNull() ?: JSONObject()

        baseRoot.put("configVersion", model.configVersion)
        baseRoot.put("detailLog", model.detailLog)
        baseRoot.put("errorOnlyLog", model.errorOnlyLog)
        baseRoot.put("maxLogSize", model.maxLogSize.coerceIn(64, 16384))
        baseRoot.put("forceMountData", model.forceMountData)
        baseRoot.put("disableActivityLaunchProtection", model.disableActivityLaunchProtection)
        baseRoot.put("altAppDataIsolation", model.altAppDataIsolation)
        baseRoot.put("altVoldAppDataIsolation", model.altVoldAppDataIsolation)
        baseRoot.put("skipSystemAppDataIsolation", model.skipSystemAppDataIsolation)

        if (!baseRoot.has("ignoredPackagesForPresets")) {
            baseRoot.put("ignoredPackagesForPresets", JSONArray())
        }
        if (!baseRoot.has("settingsTemplates")) {
            baseRoot.put("settingsTemplates", JSONObject())
        }
        if (!baseRoot.has("disabledHooks")) {
            baseRoot.put("disabledHooks", JSONArray())
        }

        val templatesObj = JSONObject()
        for ((name, tpl) in model.templates.toSortedMap()) {
            if (name.isBlank()) continue
            val tObj = JSONObject()
            tObj.put("isWhitelist", tpl.isWhitelist)
            tObj.put("appList", tpl.appList.distinct().sorted().toJsonArray())
            templatesObj.put(name, tObj)
        }
        baseRoot.put("templates", templatesObj)

        val oldScopeObj = baseRoot.optJSONObject("scope")
        val newScopeObj = JSONObject()
        for ((pkg, entry) in model.scope.toSortedMap()) {
            if (pkg.isBlank()) continue
            // 若原 scope 中存在该包名，先拷贝原对象以保留 applySettingTemplates / extraSettings 等高级字段
            val sObj = oldScopeObj?.optJSONObject(pkg)?.let { JSONObject(it.toString()) } ?: JSONObject()
            sObj.put("useWhitelist", entry.useWhitelist)
            sObj.put("excludeSystemApps", entry.excludeSystemApps)
            sObj.put("hideInstallationSource", entry.hideInstallationSource)
            sObj.put("hideSystemInstallationSource", entry.hideSystemInstallationSource)
            sObj.put("excludeTargetInstallationSource", entry.excludeTargetInstallationSource)
            sObj.put("invertActivityLaunchProtection", entry.invertActivityLaunchProtection)
            sObj.put("excludeVoldIsolation", entry.excludeVoldIsolation)
            if (!sObj.has("restrictedZygotePermissions")) {
                sObj.put("restrictedZygotePermissions", JSONArray())
            }
            sObj.put("applyTemplates", entry.applyTemplates.distinct().sorted().toJsonArray())
            sObj.put("applyPresets", entry.applyPresets.distinct().sorted().toJsonArray())
            if (!sObj.has("applySettingTemplates")) {
                sObj.put("applySettingTemplates", JSONArray())
            }
            if (!sObj.has("applySettingsPresets")) {
                sObj.put("applySettingsPresets", JSONArray())
            }
            if (!sObj.has("extraSettings")) {
                sObj.put("extraSettings", JSONObject().put("settingsList", JSONArray()))
            }
            sObj.put("extraAppList", entry.extraAppList.distinct().sorted().toJsonArray())
            sObj.put("extraOppositeAppList", entry.extraOppositeAppList.distinct().sorted().toJsonArray())
            newScopeObj.put(pkg, sObj)
        }
        baseRoot.put("scope", newScopeObj)

        return baseRoot.toString(2)
    }

    /**
     * 解析 `status.json`，返回 `(workMode, managerUid)`。
     */
    fun parseStatus(rawJson: String): Pair<Int?, Int?> {
        if (rawJson.isBlank()) return null to null
        return runCatching {
            val obj = JSONObject(rawJson)
            val workMode = if (obj.has("workMode") && !obj.isNull("workMode")) obj.optInt("workMode") else null
            val managerUid = if (obj.has("managerUid") && !obj.isNull("managerUid")) obj.optInt("managerUid") else null
            workMode to managerUid
        }.getOrDefault(null to null)
    }

    /**
     * 解析 `preset_cache_v2.json`。
     */
    fun parsePresetCache(rawJson: String): HmaOssPresetCache {
        if (rawJson.isBlank()) return HmaOssPresetCache()
        return runCatching {
            val root = JSONObject(rawJson)
            val cacheObj = root.optJSONObject("cache")
            val categories = linkedMapOf<String, List<String>>()
            if (cacheObj != null) {
                for (key in cacheObj.keys().asSequence().sorted()) {
                    categories[key] = cacheObj.optJSONArray(key).toDistinctStringList().sorted()
                }
            }
            val risky = root.optJSONArray("riskyPackageCache").toDistinctStringList().sorted()
            HmaOssPresetCache(categories = categories, riskyPackages = risky)
        }.getOrDefault(HmaOssPresetCache())
    }

    /**
     * 合并或覆盖导入的配置。
     * - [overwrite] = true：完全使用 [imported]（保留 `configVersion` 不低于当前默认值）。
     * - [overwrite] = false：合并模板（同名模板并集 appList，保留原有黑白名单模式）与作用域（保留既有项并补充新项/并集模板引用），并保留当前基底 `rawJson`。
     */
    fun mergeImportedConfig(
        current: HmaOssConfigModel,
        imported: HmaOssConfigModel,
        overwrite: Boolean
    ): HmaOssConfigModel {
        if (overwrite) {
            return imported.copy(
                configVersion = maxOf(imported.configVersion, HmaOssConfigModel.DEFAULT_CONFIG_VERSION)
            )
        }

        val mergedTemplates = current.templates.toMutableMap()
        for ((name, inc) in imported.templates) {
            val existing = mergedTemplates[name]
            mergedTemplates[name] = if (existing == null) {
                inc.copy(appList = inc.appList.distinct().sorted())
            } else {
                existing.copy(appList = (existing.appList + inc.appList).distinct().sorted())
            }
        }

        val mergedScope = current.scope.toMutableMap()
        for ((pkg, inc) in imported.scope) {
            val existing = mergedScope[pkg]
            mergedScope[pkg] = if (existing == null) {
                inc.copy(
                    applyTemplates = inc.applyTemplates.distinct().sorted(),
                    applyPresets = inc.applyPresets.distinct().sorted(),
                    extraAppList = inc.extraAppList.distinct().sorted(),
                    extraOppositeAppList = inc.extraOppositeAppList.distinct().sorted()
                )
            } else {
                existing.copy(
                    applyTemplates = (existing.applyTemplates + inc.applyTemplates).distinct().sorted(),
                    applyPresets = (existing.applyPresets + inc.applyPresets).distinct().sorted(),
                    extraAppList = (existing.extraAppList + inc.extraAppList).distinct().sorted(),
                    extraOppositeAppList = (existing.extraOppositeAppList + inc.extraOppositeAppList).distinct().sorted()
                )
            }
        }

        return current.copy(
            configVersion = maxOf(current.configVersion, imported.configVersion, HmaOssConfigModel.DEFAULT_CONFIG_VERSION),
            templates = mergedTemplates,
            scope = mergedScope
        )
    }

    /**
     * 汇总指定分类下的推荐隐藏包名（默认排除空串并排序去重）。
     */
    fun collectRecommendedHidePackages(
        presets: HmaOssPresetCache,
        categories: Set<String> = DEFAULT_RECOMMENDED_CATEGORIES
    ): List<String> {
        val result = linkedSetOf<String>()
        for (cat in categories) {
            presets.categories[cat]?.forEach { pkg ->
                if (pkg.isNotBlank()) result += pkg.trim()
            }
        }
        return result.sorted()
    }

    /**
     * 将 [packagesToAdd] 合并到指定模板 [templateName] 中（若不存在则创建黑名单模板）。
     */
    fun applyPackagesToTemplate(
        config: HmaOssConfigModel,
        templateName: String,
        packagesToAdd: Collection<String>
    ): HmaOssConfigModel {
        val normalizedName = templateName.trim().ifEmpty { HmaOssConfigModel.DEFAULT_TEMPLATE_NAME }
        val existing = config.templates[normalizedName]
        val mergedApps = ((existing?.appList ?: emptyList()) + packagesToAdd)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
        val updatedTemplates = config.templates.toMutableMap().apply {
            put(
                normalizedName,
                (existing ?: HmaOssTemplate(isWhitelist = false)).copy(appList = mergedApps)
            )
        }
        return config.copy(templates = updatedTemplates)
    }

    private fun JSONArray?.toDistinctStringList(): List<String> {
        if (this == null) return emptyList()
        val set = linkedSetOf<String>()
        for (i in 0 until length()) {
            val s = optString(i, "").trim()
            if (s.isNotEmpty()) set += s
        }
        return set.toList()
    }

    private fun Collection<String>.toJsonArray(): JSONArray {
        val arr = JSONArray()
        for (item in this) {
            arr.put(item)
        }
        return arr
    }
}
