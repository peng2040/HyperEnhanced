/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Offline emergency execution plane for hectl (zero main-App dependency).
 */
#pragma once

#include "cli_types.h"

#include <string>

namespace he::cli {

int cmd_offline_health(const GlobalOptions &opts, const std::string &filter_target);
int cmd_offline_log_host(const GlobalOptions &opts,
                         bool follow,
                         const std::string &tag_filter,
                         int limit);
int cmd_offline_config_dump(const GlobalOptions &opts);
int cmd_offline_config_diff(const GlobalOptions &opts);
int cmd_offline_config_export(const GlobalOptions &opts, const std::string &out_path);
int cmd_offline_switch_list(const GlobalOptions &opts);
int cmd_offline_switch_get(const GlobalOptions &opts, const std::string &key);
int cmd_offline_host_list(const GlobalOptions &opts);
int cmd_offline_host_restart(const GlobalOptions &opts, const std::string &target);
int cmd_offline_circuit_list(const GlobalOptions &opts);
int cmd_offline_zygisk_status(const GlobalOptions &opts);
int cmd_offline_zygisk_set_disabled(const GlobalOptions &opts, bool disable);
int cmd_offline_diag_bundle(const GlobalOptions &opts,
                            const std::string &format,
                            const std::string &out_path);

}  // namespace he::cli
