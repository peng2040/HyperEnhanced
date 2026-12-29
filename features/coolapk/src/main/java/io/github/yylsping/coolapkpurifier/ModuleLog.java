/*
 * Copyright (c) 2026 yylsping
 * Licensed under the MIT License (https://github.com/yylsping/coolapk-purifier, v2.11.0).
 * Ported for HyperEnhanced integration.
 */
package io.github.yylsping.coolapkpurifier;

import android.util.Log;

import com.hyper.enhanced.logging.HyperLog;

import io.github.libxposed.api.XposedModule;

final class ModuleLog {
    private static final String TAG = "CoolApkPurifier";

    private final XposedModule module;

    ModuleLog(XposedModule module) {
        this.module = module;
    }

    void info(String message) {
        try {
            HyperLog.INSTANCE.i(TAG, message, null);
        } catch (Throwable ignored) {
            // Diagnostics must never affect host behavior.
        }
        if (module != null) {
            try {
                module.log(Log.INFO, TAG, message);
            } catch (Throwable failure) {
                androidLogFailure("LSPosed info log sink failed", failure);
            }
        }
    }

    void error(String message, Throwable throwable) {
        try {
            HyperLog.INSTANCE.e(TAG, message, throwable);
        } catch (Throwable ignored) {
            // Preserve the framework sink attempt below.
        }
        if (module != null) {
            try {
                if (throwable == null) {
                    module.log(Log.ERROR, TAG, message);
                } else {
                    module.log(Log.ERROR, TAG, message, throwable);
                }
            } catch (Throwable failure) {
                androidLogFailure("LSPosed error log sink failed", failure);
            }
        }
    }

    private static void androidLogFailure(String message, Throwable failure) {
        try {
            Log.e(TAG, message, failure);
        } catch (Throwable ignored) {
            // There is no remaining safe diagnostics sink.
        }
    }
}
