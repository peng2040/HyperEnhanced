package com.hyper.enhanced.intentresolver.hook

internal sealed interface SchemeDecision {
    data object PassThrough : SchemeDecision
    data object Block : SchemeDecision
    data object ForceChooser : SchemeDecision
    data class PinTarget(val targetPackage: String) : SchemeDecision
}

internal object IntentResolverPolicyEvaluator {

    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SENDTO = "android.intent.action.SENDTO"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"

    private val SHARE_ACTIONS = setOf(ACTION_SEND, ACTION_SENDTO, ACTION_SEND_MULTIPLE)

    fun evaluateScheme(
        callingPackage: String?,
        action: String?,
        rawScheme: String?,
        explicitTargetPackage: String?,
        config: IntentResolverHookConfig
    ): SchemeDecision {
        if (!config.globalEnabled || !config.masterEnabled) return SchemeDecision.PassThrough
        val scheme = IntentResolverHookConfig.normalizeScheme(rawScheme)
        if (scheme.isEmpty()) return SchemeDecision.PassThrough
        if (!config.allowProtectedSystemSchemes && scheme in IntentResolverHookConfig.PROTECTED_SYSTEM_SCHEMES) {
            return SchemeDecision.PassThrough
        }

        val rule = config.schemeRules[scheme] ?: return SchemeDecision.PassThrough
        val caller = callingPackage.orEmpty().trim()
        val target = explicitTargetPackage.orEmpty().trim()

        // Never block self-internal navigation within the same package
        if (caller.isNotEmpty() && target.isNotEmpty() && caller == target) {
            return SchemeDecision.PassThrough
        }

        // Only gate VIEW / empty external launches unless rule explicitly targets scheme
        if (!action.isNullOrEmpty() && action != ACTION_VIEW) {
            return SchemeDecision.PassThrough
        }

        return when (rule.action) {
            SchemeRuleActionWire.ALLOW -> SchemeDecision.PassThrough
            SchemeRuleActionWire.BLOCK_EXTERNAL -> SchemeDecision.Block
            SchemeRuleActionWire.FORCE_CHOOSER -> SchemeDecision.ForceChooser
            SchemeRuleActionWire.PIN_TARGET -> {
                val pinned = rule.pinnedTargetPackage.trim()
                if (pinned.isEmpty()) SchemeDecision.PassThrough
                else SchemeDecision.PinTarget(pinned)
            }
            SchemeRuleActionWire.BY_CALLER -> {
                when {
                    caller.isNotEmpty() && rule.allowedCallers.isNotEmpty() && caller !in rule.allowedCallers ->
                        SchemeDecision.Block
                    caller.isNotEmpty() && caller in rule.blockedCallers ->
                        SchemeDecision.Block
                    else -> SchemeDecision.PassThrough
                }
            }
        }
    }

    fun shouldFilterResolvedTarget(
        action: String?,
        targetPackage: String?,
        config: IntentResolverHookConfig
    ): Boolean {
        if (!config.globalEnabled || !config.masterEnabled) return false
        val pkg = targetPackage.orEmpty().trim()
        if (pkg.isEmpty()) return false
        return when (action) {
            in SHARE_ACTIONS -> pkg in config.hiddenSharePackages
            ACTION_VIEW -> pkg in config.hiddenOpenPackages
            else -> false
        }
    }
}
