#pragma once

#include "home_metrics.h"
#include "resolve/elf_snapshot.h"

namespace mihelper {
    struct PredictiveBackPlan {
        uint64_t divide = 0;
        uint32_t word = 0;
        unsigned denominator_register = 0, distance_register = 0;
        std::vector<resolve::Function> checks;
        HomeMetricsPlan metrics;
    };

    bool resolve_predictive_back(const resolve::ElfSnapshot &, PredictiveBackPlan &,
                                 const char *&reason);
}
