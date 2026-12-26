#include "core/instruction_hook.h"
#include "core/memory_guard.h"
#include "core/shadowhook_loader.h"
#include "core/log.h"
#include <cstdlib>
#include <cstring>
#include <sys/mman.h>

namespace mihelper {
    namespace {
        bool single_instruction_patch(uintptr_t target) {
            char *records = shadowhook_get_records(SHADOWHOOK_RECORD_ITEM_TRACE);
            if (!records) return false;
            bool found = false, valid = false;
            char *state = nullptr;
            for (char *part = strtok_r(records, ";\n", &state); part;
                 part = strtok_r(nullptr, ";\n", &state)) {
                if (part[0] != 'T' || part[1] != '|') continue;
                char *end = nullptr;
                const auto address = static_cast<uintptr_t>(std::strtoull(part + 2, &end, 16));
                if (address != target || !end || *end != '|') continue;
                found = true;
                valid = std::strcspn(end + 1, "|") == 8;
            }
            std::free(records);
            return found && valid;
        }
// Pinned 2.0.1 traces identify patched ranges and islands, including ELF gaps.
// Preserve only those pages from HYOS reclamation, never an entire ELF.
        bool protect_shadowhook_pages(bool allow_empty = false) {
            char *records = shadowhook_get_records(SHADOWHOOK_RECORD_ITEM_TRACE);
            if (!records) return allow_empty;
            bool ok = true;
            char *state = nullptr;
            for (char *part = strtok_r(records, ";\n", &state); part; part = strtok_r(nullptr,
                                                                                      ";\n",
                                                                                      &state)) {
                if (!part[0] || part[1] != '|') continue;
                const char tag = part[0];
                if (tag != 'T' && tag != 'X' && tag != 'W' && tag != 'e' && tag != 'E') continue;
                char *end = nullptr;
                const auto address = static_cast<uintptr_t>(std::strtoull(part + 2, &end, 16));
                if (!address || !end || *end != '|') {
                    ok = false;
                    break;
                }
                const char *bytes = end + 1;
                if (tag == 'X' || tag == 'W' || tag == 'e') {
                    bytes = std::strchr(bytes, '|');
                    if (!bytes) {
                        ok = false;
                        break;
                    }
                    ++bytes;
                }
                const size_t digits = std::strcspn(bytes, "|");
                if (!digits || digits % 2 || !protect_native_range(address, digits / 2)) {
                    ok = false;
                    break;
                }
            }
            std::free(records);
            return ok;
        }

        bool ensure_interceptor(const NativeApiEntries *api, const char *&reason) {
            static bool ready = false;
            if (ready) return true;
            if (!ensure_native_page_guard(api)) {
                reason = "page_guard_failed";
                return false;
            }
            if (std::strcmp(shadowhook_get_version(), "shadowhook version " SHADOWHOOK_VERSION) != 0) {
                reason = "shadowhook_version_mismatch";
                return false;
            }
            const bool shim_installed = prepare_shadowhook_loader(
                    reinterpret_cast<void *>(shadowhook_init));
            shadowhook_set_recordable(true);
            const int result = shadowhook_init(SHADOWHOOK_MODE_UNIQUE, false);
            if (result != 0) {
                reason = shim_installed ? "shadowhook_init_failed"
                                        : "shadowhook_dlopen_shim_failed";
                MH_LOG(ANDROID_LOG_WARN, "MiHelper.Native",
                       "ShadowHook %s shim=%d init=%d", SHADOWHOOK_VERSION, shim_installed, result);
                return false;
            }
            const bool protected_ok = protect_shadowhook_pages(!shim_installed);
            if (!protected_ok) {
                reason = "shadowhook_protect_init_failed";
            }
            MH_LOG(protected_ok ? ANDROID_LOG_INFO : ANDROID_LOG_WARN,
                   "MiHelper.Native", "ShadowHook %s shim=%d init=%d protected=%d",
                   SHADOWHOOK_VERSION, shim_installed, result, protected_ok);
            return ready = protected_ok;
        }
    }

    void InstructionHook::dispatch(shadowhook_cpu_context_t *raw, void *data) {
        auto &hook = *static_cast<InstructionHook *>(data);
        if (!hook.enabled_.load(std::memory_order_acquire)) return;
        NativeContext context(*raw);
        hook.callback_(context, hook.data_);
    }

    bool InstructionHook::install(const Image &image, uintptr_t offset, uint32_t expected,
                                  InstructionCallback callback, void *data,
                                  const NativeApiEntries *api, bool require_single_instruction,
                                  const char **failure_reason) {
        auto fail = [&](const char *reason) {
            if (failure_reason) *failure_reason = reason;
            return false;
        };
        if (offset > UINTPTR_MAX - image.bias) return fail("word_mismatch");
        const uintptr_t address = image.bias + offset;
        if (stub_) {
            if (address_ == address && callback_ == callback && data_ == data &&
                (!require_single_instruction || single_instruction_)) {
                return true;
            }
            return fail("word_mismatch");
        }
        if (!callback || offset % 4 || !image.contains(address, 4, PF_R | PF_X) ||
            !image.word(offset, expected))
            return fail("word_mismatch");
        const char *init_reason = "shadowhook_init_failed";
        if (!ensure_interceptor(api, init_reason)) return fail(init_reason);
        if (!protect_native_range(address, 4)) return fail("target_page_guard_failed");
        const int protection = mapping_protection(address);
        if (protection < 0 || !(protection & PROT_EXEC)) return fail("target_not_executable");
        callback_ = callback;
        data_ = data;
        // A callback exposed during installation stays inert until publication.
        void *stub = shadowhook_intercept_instr_addr(reinterpret_cast<void *>(address), dispatch,
                                                     this,
                                                     SHADOWHOOK_INTERCEPT_WITH_FPSIMD_READ_WRITE);
        const int error = shadowhook_get_errno();
        const bool protected_ok = protect_shadowhook_pages(false);
        const bool span_ok = !require_single_instruction || single_instruction_patch(address);
        if (!stub || !protected_ok || !span_ok) {
            if (stub) shadowhook_unintercept(stub);
            MH_LOG(ANDROID_LOG_WARN, "MiHelper.Native",
                   "Intercept +%lx failed errno=%d protected=%d span=%d",
                   static_cast<unsigned long>(offset), error, protected_ok, span_ok);
            return fail("shadowhook_intercept_failed");
        }
        address_ = address;
        stub_ = stub;
        single_instruction_ = require_single_instruction;
        enabled_.store(true, std::memory_order_release);
        return true;
    }
}
