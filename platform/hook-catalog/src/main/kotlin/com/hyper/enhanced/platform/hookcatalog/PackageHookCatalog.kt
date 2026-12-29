package com.hyper.enhanced.platform.hookcatalog

import com.hyper.enhanced.hookkit.FeatureHookPlugin

/**
 * 不可变 Hook 注册表：支持按宿主包名与 `system_server` 注册多个 [FeatureHookPlugin] 与单元元数据。
 */
class PackageHookCatalog private constructor(
    val systemServerPlugins: List<FeatureHookPlugin>,
    private val pluginsByPackage: Map<String, List<FeatureHookPlugin>>,
    val allPlugins: List<FeatureHookPlugin>,
    private val profilesByPackage: Map<String, HostPackageProfile>
) {
    val registeredPackages: Set<String> get() = pluginsByPackage.keys

    val allProfiles: List<HostPackageProfile> get() = profilesByPackage.values.toList()

    fun pluginsForPackage(packageName: String): List<FeatureHookPlugin> =
        pluginsByPackage[packageName].orEmpty()

    fun profileForPackage(packageName: String): HostPackageProfile? =
        profilesByPackage[packageName]

    fun allUnitStatusSpecs(): List<Pair<String, UnitStatusSpec>> = buildList {
        profilesByPackage.values.forEach { profile ->
            profile.unitStatusSpecs.forEach { spec ->
                add(profile.packageName to spec)
            }
        }
    }

    class Builder {
        private val systemPlugins = LinkedHashMap<String, FeatureHookPlugin>()
        private val packagePlugins = LinkedHashMap<String, LinkedHashMap<String, FeatureHookPlugin>>()
        private val allPluginsById = LinkedHashMap<String, FeatureHookPlugin>()
        private val profiles = LinkedHashMap<String, HostPackageProfile>()

        fun registerPlugin(plugin: FeatureHookPlugin): Builder {
            allPluginsById[plugin.pluginId] = plugin
            if (plugin.handlesSystemServer) {
                systemPlugins[plugin.pluginId] = plugin
            }
            for (pkg in plugin.targetPackages) {
                val trimmed = pkg.trim()
                if (trimmed.isNotEmpty()) {
                    packagePlugins.getOrPut(trimmed) { LinkedHashMap() }[plugin.pluginId] = plugin
                }
            }
            return this
        }

        fun registerSystemServerPlugin(plugin: FeatureHookPlugin): Builder {
            allPluginsById[plugin.pluginId] = plugin
            systemPlugins[plugin.pluginId] = plugin
            return this
        }

        fun registerPluginForPackage(packageName: String, plugin: FeatureHookPlugin): Builder {
            val trimmed = packageName.trim()
            require(trimmed.isNotEmpty()) { "packageName must not be blank" }
            allPluginsById[plugin.pluginId] = plugin
            packagePlugins.getOrPut(trimmed) { LinkedHashMap() }[plugin.pluginId] = plugin
            return this
        }

        fun registerHostProfile(profile: HostPackageProfile): Builder {
            profiles[profile.packageName] = profile
            return this
        }

        fun build(): PackageHookCatalog {
            val frozenPackages = packagePlugins.mapValues { (_, map) -> map.values.toList() }.toMap()
            return PackageHookCatalog(
                systemServerPlugins = systemPlugins.values.toList(),
                pluginsByPackage = frozenPackages,
                allPlugins = allPluginsById.values.toList(),
                profilesByPackage = profiles.toMap()
            )
        }
    }

    companion object {
        fun builder(): Builder = Builder()
    }
}
