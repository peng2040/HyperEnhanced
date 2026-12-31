package com.hyper.enhanced.root

import com.hyper.enhanced.contract.ContentProviderRuleSpec
import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.RootBroadcastSpec
import com.hyper.enhanced.contract.RootFileSlotSpec
import com.hyper.enhanced.contract.RootPolicyDescriptor

/**
 * 单个调用方的不可变最小权限视图。
 */
data class CallerPolicy(
    val callerId: String,
    val allowedHostPackages: Set<String>,
    val deConfigHostPackages: Set<String>,
    val forceStoppablePackages: Set<String>,
    val allowedSystemProps: Set<String>,
    val allowedFileSlotsById: Map<String, RootFileSlotSpec>,
    val allowedBroadcastsById: Map<String, RootBroadcastSpec>,
    val allowedContentRulesById: Map<String, ContentProviderRuleSpec>,
    val healthProbes: List<HealthProbeSpec>,
    val allowedExternalIds: Set<Int>
)

/**
 * 启动期一次性冻结的 Root 策略快照（不可变）。
 *
 * 所有集合在构建时进行防御性复制与去重，冻结后不可变更。
 */
class RootPolicySnapshot private constructor(
    val callers: Map<String, CallerPolicy>,
    val healthProbes: List<HealthProbeSpec>,
    val systemConfigWriterCallers: Set<String>,
    val grantSelfPermissionCallers: Set<String>,
    val restartSystemUiCallers: Set<String>,
    val rebootCallers: Set<String>,
    val healthScanCallers: Set<String>,
    val diagnosticsLogCallers: Set<String>,
    val packageResolverDumpCallers: Set<String>,
    allowedLogcatTags: Set<String>,
    val systemlessApiCallers: Set<String> = emptySet()
) {
    /** Hard-safety capped whitelist: snapshot can narrow but never widen the fixed ceiling. */
    val allowedLogcatTags: Set<String> = allowedLogcatTags
        .intersect(DiagnosticsLogWhitelist.ALLOWED_LOGCAT_TAGS)
    val allAllowedHostPackages: Set<String> = callers.values
        .flatMapTo(LinkedHashSet()) { it.allowedHostPackages }

    val allDeConfigHostPackages: Set<String> = callers.values
        .flatMapTo(LinkedHashSet()) { it.deConfigHostPackages }

    val allForceStoppablePackages: Set<String> = callers.values
        .flatMapTo(LinkedHashSet()) { it.forceStoppablePackages }
        .filterNotTo(LinkedHashSet()) { it in RootHardSafety.PROTECTED_FORCE_STOP_PACKAGES }

    val allAllowedSystemProps: Set<String> = callers.values
        .flatMapTo(LinkedHashSet()) { it.allowedSystemProps }

    val fileSlotsById: Map<String, RootFileSlotSpec> = buildMap {
        callers.values.forEach { putAll(it.allowedFileSlotsById) }
    }

    val broadcastsById: Map<String, RootBroadcastSpec> = buildMap {
        callers.values.forEach { putAll(it.allowedBroadcastsById) }
    }

    val contentRulesById: Map<String, ContentProviderRuleSpec> = buildMap {
        callers.values.forEach { putAll(it.allowedContentRulesById) }
    }

    fun callerPolicy(callerId: String): CallerPolicy? = callers[callerId]

    companion object {
        fun fromDescriptors(
            descriptors: Collection<RootPolicyDescriptor>,
            systemConfigWriterCallers: Set<String> = emptySet(),
            grantSelfPermissionCallers: Set<String> = emptySet(),
            restartSystemUiCallers: Set<String> = emptySet(),
            rebootCallers: Set<String> = emptySet(),
            healthScanCallers: Set<String> = emptySet(),
            diagnosticsLogCallers: Set<String> = emptySet(),
            packageResolverDumpCallers: Set<String> = emptySet(),
            allowedLogcatTags: Set<String> = DiagnosticsLogWhitelist.ALLOWED_LOGCAT_TAGS,
            systemlessApiCallers: Set<String> = emptySet()
        ): RootPolicySnapshot {
            val grouped = descriptors.groupBy { it.callerId }
            val mergedCallers = LinkedHashMap<String, CallerPolicy>(grouped.size)
            val allProbesByKey = LinkedHashMap<String, HealthProbeSpec>()

            for ((callerId, list) in grouped) {
                val allowedHosts = LinkedHashSet<String>()
                val deHosts = LinkedHashSet<String>()
                val forceStoppable = LinkedHashSet<String>()
                val props = LinkedHashSet<String>()
                val slots = LinkedHashMap<String, RootFileSlotSpec>()
                val broadcasts = LinkedHashMap<String, RootBroadcastSpec>()
                val contentRules = LinkedHashMap<String, ContentProviderRuleSpec>()
                val probesByKey = LinkedHashMap<String, HealthProbeSpec>()
                val externalIds = LinkedHashSet<Int>()

                for (d in list) {
                    allowedHosts.addAll(d.allowedHostPackages)
                    deHosts.addAll(d.deConfigHostPackages)
                    forceStoppable.addAll(d.forceStoppablePackages)
                    props.addAll(d.allowedSystemProps)
                    d.allowedFileSlots.forEach { slot -> slots[slot.slotId] = slot }
                    d.allowedBroadcasts.forEach { b -> broadcasts[b.broadcastId] = b }
                    d.allowedContentRules.forEach { r -> contentRules[r.ruleId] = r }
                    d.healthProbes.forEach { p ->
                        probesByKey[p.healthKey] = p
                        allProbesByKey[p.healthKey] = p
                    }
                    externalIds.addAll(d.allowedExternalIds)
                }

                mergedCallers[callerId] = CallerPolicy(
                    callerId = callerId,
                    allowedHostPackages = allowedHosts.toSet(),
                    deConfigHostPackages = deHosts.toSet(),
                    forceStoppablePackages = forceStoppable.toSet(),
                    allowedSystemProps = props.toSet(),
                    allowedFileSlotsById = slots.toMap(),
                    allowedBroadcastsById = broadcasts.toMap(),
                    allowedContentRulesById = contentRules.toMap(),
                    healthProbes = probesByKey.values.toList(),
                    allowedExternalIds = externalIds.toSet()
                )
            }

            return RootPolicySnapshot(
                callers = mergedCallers.toMap(),
                healthProbes = allProbesByKey.values.toList(),
                systemConfigWriterCallers = systemConfigWriterCallers.toSet(),
                grantSelfPermissionCallers = grantSelfPermissionCallers.toSet(),
                restartSystemUiCallers = restartSystemUiCallers.toSet(),
                rebootCallers = rebootCallers.toSet(),
                healthScanCallers = healthScanCallers.toSet(),
                diagnosticsLogCallers = diagnosticsLogCallers.toSet(),
                packageResolverDumpCallers = packageResolverDumpCallers.toSet(),
                allowedLogcatTags = allowedLogcatTags.toSet(),
                systemlessApiCallers = systemlessApiCallers.toSet()
            )
        }
    }
}
