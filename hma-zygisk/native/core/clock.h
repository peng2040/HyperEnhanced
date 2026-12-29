/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
#pragma once

#include <cstdint>

namespace he::core {

int64_t realtime_ms();
uint64_t monotonic_ns();

}  // namespace he::core
