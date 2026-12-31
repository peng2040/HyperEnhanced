/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Restricted root-context Zygisk companion service.
 * Only handles explicit whitelist opcodes (ping, read config, atomic status write).
 */
#pragma once

namespace he::companion {

void handle_companion_client(int client_fd);

}  // namespace he::companion
