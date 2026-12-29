#pragma once

#include "image.h"
#include "native_api_types.h"
#include <cstdint>

namespace mihelper {
    bool prepare_predictive_back(const Image &, const char *&reason, bool &retryable);

    bool install_predictive_back(const Image &, const NativeApiEntries *, const char *&reason);

    void update_predictive_back(bool enabled, uint32_t width, float density,
                                float distance_dp, float curve,
                                uint64_t epoch, uint64_t revision, uint64_t expires);

    bool predictive_back_metrics(const Image &, uint32_t &width, float &density);

    void disable_predictive_back();
}
