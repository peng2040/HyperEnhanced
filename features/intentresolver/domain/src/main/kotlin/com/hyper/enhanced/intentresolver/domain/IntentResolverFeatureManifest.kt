package com.hyper.enhanced.intentresolver.domain

import com.hyper.enhanced.contract.FeatureManifest
import com.hyper.enhanced.contract.HostScopeSpec
import com.hyper.enhanced.contract.RootPolicyDescriptor

object IntentResolverFeatureManifest {
    const val FEATURE_ID = "intent_resolver"
    const val CALLER_ID = "feature_intentresolver"
    const val PKG_INTENT_RESOLVER = "com.android.intentresolver"

    val rootPolicy: RootPolicyDescriptor = RootPolicyDescriptor(
        callerId = CALLER_ID,
        allowedHostPackages = setOf(PKG_INTENT_RESOLVER)
    )

    val manifest: FeatureManifest = FeatureManifest(
        id = FEATURE_ID,
        displayName = "IntentResolver 与 Scheme 管控",
        hostScopes = listOf(
            HostScopeSpec(
                packageName = PKG_INTENT_RESOLVER,
                displayName = "IntentResolver",
                deConfigSupported = false,
                forceStoppable = true
            )
        ),
        rootPolicy = rootPolicy
    )
}
