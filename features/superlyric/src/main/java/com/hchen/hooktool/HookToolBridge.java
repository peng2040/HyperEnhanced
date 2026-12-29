package com.hchen.hooktool;

import androidx.annotation.NonNull;

import io.github.libxposed.api.XposedInterfaceWrapper;

/**
 * Package-private bridge to attach HyperEnhanced's native XposedModule wrapper into HookTool
 * without inheriting ModuleEntrance (which unconditionally hooks Application.attach in all scopes).
 */
public final class HookToolBridge {
    private HookToolBridge() {
    }

    public static void attachModule(@NonNull XposedInterfaceWrapper wrapper) {
        ModuleData.setWrapper(wrapper);
    }
}
