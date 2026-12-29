/*
 * Copyright (c) 2026 yylsping
 * Licensed under the MIT License (https://github.com/yylsping/coolapk-purifier, v2.11.0).
 * Ported for HyperEnhanced integration.
 */
package io.github.yylsping.coolapkpurifier;

import java.util.concurrent.atomic.AtomicBoolean;

/** Thread-safe one-shot flag used for first-activity trace semantics. */
final class OnceFlag {
    private final AtomicBoolean fired = new AtomicBoolean();

    boolean tryOnce() {
        return fired.compareAndSet(false, true);
    }
}
