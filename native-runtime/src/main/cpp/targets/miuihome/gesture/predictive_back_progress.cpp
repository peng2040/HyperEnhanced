#include "predictive_back_progress.h"
#include "clock.h"
#include "instruction_hook.h"
#include "log.h"
#include "resolvers/predictive_back_resolver.h"
#include <algorithm>
#include <atomic>
#include <bit>
#include <cmath>

namespace mihelper {
    namespace {
        PredictiveBackPlan plan;
        InstructionHook hook;
        std::atomic<uint64_t> deadline{0};
        std::atomic<uint32_t> threshold_bits{0};
        std::atomic<uint32_t> curve_bits{std::bit_cast<uint32_t>(1.8f)};
        uint64_t control_epoch = 0, applied_revision = 0;

        void progress(NativeContext &context, void *) {
            // Reentrancy fail-open guard: never recurse or stall launcher gesture thread.
            thread_local bool in_progress = false;
            if (in_progress) return;
            struct ScopedReset {
                bool &flag;
                explicit ScopedReset(bool &f) : flag(f) { flag = true; }
                ~ScopedReset() { flag = false; }
            } guard(in_progress);

            const uint64_t lease = deadline.load(std::memory_order_acquire);
            if (!lease) return;
            const uint64_t now = monotonic_ns();
            if (!now || now >= lease) return;
            if (plan.distance_register >= 32 || plan.denominator_register >= 32) return;
            const auto threshold = std::bit_cast<float>(
                    threshold_bits.load(std::memory_order_acquire));
            const auto curve = std::bit_cast<float>(
                    curve_bits.load(std::memory_order_acquire));
            const float distance = context.s(plan.distance_register);
            if (deadline.load(std::memory_order_acquire) != lease || !std::isfinite(threshold) ||
                threshold <= 0.0f || !std::isfinite(curve) || curve < 1.0f || curve > 3.0f ||
                context.s(plan.denominator_register) != 100.0f ||
                !std::isfinite(distance))
                return;
            // Only this original FDIV's inputs change. Its following clamp and
            // event/callback remain native; arrow/hold/haptic processing has its own path.
            if (curve <= 1.001f) {
                context.set_s(plan.denominator_register, threshold);
                return;
            }
            const float t = std::clamp(distance / threshold, 0.0f, 1.0f);
            const float p = (t <= 0.0f) ? 0.0f : (t >= 1.0f ? 1.0f : 1.0f - std::pow(1.0f - t, curve));
            if (!std::isfinite(p)) return;
            context.set_s(plan.distance_register, p);
            context.set_s(plan.denominator_register, 1.0f);
        }
    }

    bool prepare_predictive_back(const Image &image, const char *&reason, bool &retryable) {
        resolve::ElfSnapshot snapshot;
        resolve::SnapshotReadDiagnostics diagnostics;
        reason = "predictive live ELF read failed";
        retryable = false;
        if (!resolve::snapshot_live(image, snapshot, &diagnostics)) {
            retryable = diagnostics.retryable;
            return false;
        }
        if (!resolve_predictive_back(snapshot, plan, reason)) return false;
        for (const auto f: plan.checks)
            for (auto pc = f.begin; pc < f.end; pc += 4)
                if (!image.word(pc, snapshot.word(pc).value_or(0))) {
                    reason = "predictive source changed after snapshot";
                    return false;
                }
        MH_LOG(ANDROID_LOG_INFO, "MiHelper.Native",
               "PredictiveBack resolved divide=+%lx distance=S%u divisor=S%u",
               static_cast<unsigned long>(plan.divide), plan.distance_register,
               plan.denominator_register);
        return true;
    }

    bool install_predictive_back(const Image &image, const NativeApiEntries *api,
                                 const char *&reason) {
        disable_predictive_back();
        reason = "shadowhook_intercept_failed";
        return hook.install(image, plan.divide, plan.word, progress, nullptr, api, true, &reason);
    }

    bool predictive_back_metrics(const Image &image, uint32_t &width, float &density) {
        return read_home_metrics(image, plan.metrics, width, density);
    }

    void update_predictive_back(bool enabled, uint32_t width, float density,
                                float distance_dp, float curve,
                                uint64_t epoch, uint64_t revision, uint64_t expires) {
        // Ignore stale/out-of-order updates before touching the active lease.
        if (epoch < control_epoch || (epoch == control_epoch && revision < applied_revision))
            return;
        disable_predictive_back();
        control_epoch = epoch;
        applied_revision = revision;
        if (!enabled || !width || width > 65536 || !std::isfinite(density) || density <= 0 ||
            density > 16 || !std::isfinite(distance_dp) || distance_dp <= 0 ||
            !std::isfinite(curve))
            return;
        const float safe_distance_dp = std::clamp(distance_dp, 120.0f, 412.0f);
        const float safe_curve = std::clamp(curve, 1.0f, 3.0f);
        const float threshold = std::min(float(width), density * safe_distance_dp);
        threshold_bits.store(std::bit_cast<uint32_t>(threshold), std::memory_order_release);
        curve_bits.store(std::bit_cast<uint32_t>(safe_curve), std::memory_order_release);
        deadline.store(expires, std::memory_order_release);
    }

    void disable_predictive_back() { deadline.store(0, std::memory_order_release); }
}
