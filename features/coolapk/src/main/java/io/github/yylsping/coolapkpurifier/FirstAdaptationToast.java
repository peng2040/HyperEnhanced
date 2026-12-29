/*
 * Copyright (c) 2026 yylsping
 * Licensed under the MIT License (https://github.com/yylsping/coolapk-purifier, v2.11.0).
 * Ported for HyperEnhanced integration (native Toast disabled per zero-native-Toast policy).
 */

package io.github.yylsping.coolapkpurifier;

import android.content.Context;

/**
 * First on-device DexKit adaptation marker for the current stableTargetIdentity.
 * Native Toast output is disabled in HyperEnhanced; logs once per process instead.
 */
final class FirstAdaptationToast {
    static final String MESSAGE = "首次适配中，开屏广告可能显示一次，后续自动净化";

    private final OnceFlag shown = new OnceFlag();
    private final ModuleLog log;

    FirstAdaptationToast(ModuleLog log) {
        this.log = log;
    }

    void showOnce(Context context) {
        if (!shown.tryOnce()) {
            return;
        }
        log.info("firstAdaptationToast suppressed=hyperEnhancedZeroToast once=true");
    }
}
