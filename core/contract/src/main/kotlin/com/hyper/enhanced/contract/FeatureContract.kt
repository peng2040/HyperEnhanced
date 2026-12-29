package com.hyper.enhanced.contract

/**
 * Related feature group identifiers used for cross-module diagnostics and grouping.
 */
enum class RelatedGroupId(val id: String) {
    SCHEDULE("schedule"),
    PASSKEY("passkey"),
    SUPERLYRIC("superlyric"),
    SECURITY_CONTACTS("security_contacts")
}

/**
 * Declares a host package scope required by a feature.
 */
data class HostScopeSpec(
    val packageName: String,
    val displayName: String,
    val deConfigSupported: Boolean = false,
    val forceStoppable: Boolean = true,
    val isSystemServer: Boolean = false,
    val isSystemUi: Boolean = false
)

/**
 * Declares a single Hook unit health status file to probe from the main process.
 */
data class HealthProbeSpec(
    val healthKey: String,
    val unitId: String,
    val ceStatusPath: String? = null,
    val deStatusPath: String? = null,
    val optional: Boolean = false
)

/**
 * Declares a whitelisted file slot accessible through the Root policy gateway.
 */
data class RootFileSlotSpec(
    val slotId: String,
    val targetPackage: String,
    val path: String,
    val allowWrite: Boolean = false,
    val allowRead: Boolean = false,
    val allowDelete: Boolean = false,
    val deviceProtected: Boolean = false
)

/**
 * Declares a whitelisted broadcast action accessible through the Root policy gateway.
 */
data class RootBroadcastSpec(
    val broadcastId: String,
    val action: String,
    val targetPackage: String
)

/**
 * Declares a whitelisted ContentProvider rule accessible through the Root policy gateway.
 */
data class ContentProviderRuleSpec(
    val ruleId: String,
    val authority: String,
    val path: String,
    val uri: String,
    val allowQuery: Boolean = false,
    val allowUpsert: Boolean = false,
    val allowDelete: Boolean = false,
    val allowedColumns: Set<String> = emptySet(),
    val managedExternalIds: Set<Int> = emptySet()
)

/**
 * Least-privilege Root policy descriptor contributed by a feature at startup.
 */
data class RootPolicyDescriptor(
    val callerId: String,
    val allowedHostPackages: Set<String> = emptySet(),
    val deConfigHostPackages: Set<String> = emptySet(),
    val forceStoppablePackages: Set<String> = emptySet(),
    val allowedSystemProps: Set<String> = emptySet(),
    val allowedFileSlots: List<RootFileSlotSpec> = emptyList(),
    val allowedBroadcasts: List<RootBroadcastSpec> = emptyList(),
    val allowedContentRules: List<ContentProviderRuleSpec> = emptyList(),
    val healthProbes: List<HealthProbeSpec> = emptyList(),
    val allowedExternalIds: Set<Int> = emptySet()
)

/**
 * Static manifest contributed by a feature module to the composition root.
 */
data class FeatureManifest(
    val id: String,
    val displayName: String,
    val relatedGroupIds: Set<RelatedGroupId> = emptySet(),
    val hostScopes: List<HostScopeSpec> = emptyList(),
    val rootPolicy: RootPolicyDescriptor? = null
)
