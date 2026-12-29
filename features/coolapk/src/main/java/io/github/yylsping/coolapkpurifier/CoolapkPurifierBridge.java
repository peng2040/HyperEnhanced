/*
 * Copyright (c) 2026 yylsping
 * Licensed under the MIT License (https://github.com/yylsping/coolapk-purifier, v2.11.0).
 * Thin adapter bridge for HyperEnhanced integration.
 */

package io.github.yylsping.coolapkpurifier;

import android.content.pm.ApplicationInfo;

import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;

/**
 * Thin public bridge exposing the package-private CoolapkPurifier engine to
 * {@code com.hyper.enhanced.coolapk.CoolApkHookCoordinator} without widening
 * visibility across the 90+ verbatim upstream core classes.
 */
public final class CoolapkPurifierBridge {
    public static final String TARGET_PACKAGE = "com.coolapk.market";

    public interface StatusCallback {
        void onStatus(boolean ok, boolean partial, String error);
    }

    private static final AtomicBoolean installed = new AtomicBoolean(false);
    // Retain strong reference so libxposed HookHandle objects stay alive for host lifetime.
    private static volatile HookCoordinator retainedCoordinator;

    private CoolapkPurifierBridge() {
    }

    /** Validates a bottom-navigation hidden bitmask using upstream's exact invariant. */
    public static boolean isValidBottomNavigationMask(int mask) {
        return BottomNavigationSelection.validMask(mask);
    }

    /**
     * Installs the ported CoolapkPurifier coordinator with an authoritative
     * read-only configuration snapshot supplied by HyperEnhanced.
     *
     * @return true if installed (or already installed), false on failure.
     */
    public static boolean install(
            XposedModule module,
            ClassLoader primaryLoader,
            ApplicationInfo moduleInfo,
            long moduleVersionCode,
            byte[] authoritativeConfigJson,
            StatusCallback statusCallback) {
        if (!installed.compareAndSet(false, true)) {
            return true;
        }
        ModuleLog log = new ModuleLog(module);
        try {
            DexKitNativeLoader.configure(() ->
                    DexKitNativeLoader.Location.fromFramework(moduleInfo, moduleVersionCode));
            ConfigStore readOnlyStore = new ReadOnlyAuthoritativeConfigStore(authoritativeConfigJson);
            HookCoordinator.StatusListener listener = statusCallback == null
                    ? null
                    : statusCallback::onStatus;
            HookCoordinator coordinator = new HookCoordinator(
                    module,
                    log,
                    primaryLoader,
                    moduleInfo,
                    readOnlyStore,
                    listener);
            coordinator.install();
            retainedCoordinator = coordinator;
            log.info("CoolapkPurifierBridge installed for HyperEnhanced");
            return true;
        } catch (Throwable throwable) {
            installed.set(false);
            log.error("CoolapkPurifierBridge installation failed", throwable);
            if (statusCallback != null) {
                String msg = throwable.getMessage();
                statusCallback.onStatus(false, false,
                        msg != null && !msg.isEmpty() ? msg : throwable.getClass().getSimpleName());
            }
            return false;
        }
    }

    private static final class ReadOnlyAuthoritativeConfigStore implements ConfigStore {
        private final byte[] snapshot;

        ReadOnlyAuthoritativeConfigStore(byte[] snapshot) {
            this.snapshot = snapshot == null ? null : snapshot.clone();
        }

        @Override
        public byte[] read() {
            return snapshot == null ? null : snapshot.clone();
        }

        @Override
        public boolean write(byte[] value, String reason) {
            // Authoritative configuration is managed exclusively by HyperEnhanced main app.
            return true;
        }

        @Override
        public boolean isAvailable() {
            return snapshot != null;
        }

        @Override
        public String backendName() {
            return "hyperEnhancedAuthoritativeConfig";
        }

        @Override
        public int persistentWriteCount() {
            return 0;
        }
    }
}
