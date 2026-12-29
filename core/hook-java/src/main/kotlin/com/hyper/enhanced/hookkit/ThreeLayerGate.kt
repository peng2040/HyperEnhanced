package com.hyper.enhanced.hookkit

import com.hyper.enhanced.contract.HookConfigKeys
import org.json.JSONObject

/**
 * Zero-side-effect three-layer Hook activation gate:
 * `globalEnabled && masterEnabled && subSwitch`.
 */
object ThreeLayerGate {
    fun isEnabled(
        config: JSONObject,
        masterKey: String,
        subKey: String,
        globalKey: String = HookConfigKeys.KEY_GLOBAL_ENABLED,
        defaultGlobal: Boolean = true,
        defaultMaster: Boolean = true,
        defaultSub: Boolean = true
    ): Boolean {
        return config.optBoolean(globalKey, defaultGlobal) &&
            config.optBoolean(masterKey, defaultMaster) &&
            config.optBoolean(subKey, defaultSub)
    }

    fun isGlobalAndMasterEnabled(
        config: JSONObject,
        masterKey: String,
        globalKey: String = HookConfigKeys.KEY_GLOBAL_ENABLED,
        defaultGlobal: Boolean = true,
        defaultMaster: Boolean = true
    ): Boolean {
        return config.optBoolean(globalKey, defaultGlobal) &&
            config.optBoolean(masterKey, defaultMaster)
    }
}
