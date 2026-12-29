/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * M1 built-in heartbeat probe target verifying module load -> companion IPC ->
 * atomic zygisk_status.json persistence.
 */
#pragma once

#include "target_registry.h"

namespace he::targets {

core::ZygiskTarget health_beacon_target();

}  // namespace he::targets
