/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Built-in heartbeat probe targets verifying module load -> companion IPC ->
 * atomic zygisk_status.json persistence across both ART/Zygisk v4 and
 * HyperOS 4 Rust Runtime (hyos_runtime).
 */
#pragma once

#include "target_registry.h"

namespace he::targets {

core::ZygiskTarget health_beacon_target();
core::HyosTarget hyos_health_beacon_target();

}  // namespace he::targets
