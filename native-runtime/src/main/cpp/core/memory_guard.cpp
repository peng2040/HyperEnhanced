#include "memory_guard.h"
#include <atomic>
#include <cerrno>
#include <cstdio>
#include <dlfcn.h>
#include <sys/mman.h>
#include <unistd.h>

namespace mihelper {
    namespace {
        using Madvise = int (*)(void *, size_t, int);
        void *madvise_backup = nullptr;
        constexpr size_t kMaxProtectedPages = 256;
        std::atomic<uintptr_t> protected_pages[kMaxProtectedPages]{};
        std::atomic<size_t> protected_count{0};
        size_t page_size = 0;
        bool guard_installed = false;

        bool protect_page(uintptr_t address) {
            const uintptr_t page = address & ~(page_size - 1);
            for (size_t i = 0; i < kMaxProtectedPages; ++i) {
                uintptr_t current = protected_pages[i].load(std::memory_order_acquire);
                if (current == page) return true;
                if (current == 0 && protected_pages[i].compare_exchange_strong(
                        current, page, std::memory_order_release)) {
                    size_t needed = i + 1;
                    size_t observed = protected_count.load(std::memory_order_acquire);
                    while (needed > observed &&
                           !protected_count.compare_exchange_weak(
                               observed, needed,
                               std::memory_order_release,
                               std::memory_order_acquire)) {
                    }
                    return true;
                }
            }
            return false;
        }

        int guarded_madvise(void *address, size_t length, int advice) {
            const auto original_madvise = reinterpret_cast<Madvise>(
                    __atomic_load_n(&madvise_backup, __ATOMIC_ACQUIRE));
            if (!original_madvise) {
                errno = ENOSYS;
                return -1;
            }
            const auto begin = reinterpret_cast<uintptr_t>(address);
            if (advice != MADV_DONTNEED || !length || begin % page_size ||
                length > UINTPTR_MAX - begin)
                return original_madvise(address, length, advice);
            const size_t count = protected_count.load(std::memory_order_acquire);
            if (count == 0) {
                return original_madvise(address, length, advice);
            }
            const size_t scan_limit = count < kMaxProtectedPages ? count : kMaxProtectedPages;
            const uintptr_t end = begin + length;
            uintptr_t cursor = begin;
            while (cursor < end) {
                uintptr_t next = end;
                for (size_t i = 0; i < scan_limit; ++i) {
                    const uintptr_t page = protected_pages[i].load(std::memory_order_acquire);
                    if (page && page >= cursor && page < next) next = page;
                }
                if (next > cursor && original_madvise(reinterpret_cast<void *>(cursor),
                                                      next - cursor, advice) != 0)
                    return -1;
                if (next == end) break;
                cursor = next + page_size;
            }
            return 0;
        }
    }

    size_t native_page_size() {
        if (page_size) return page_size;
        const long size = sysconf(_SC_PAGESIZE);
        if (size <= 0 || (size & (size - 1))) return 0;
        page_size = static_cast<size_t>(size);
        return page_size;
    }

    int mapping_protection(uintptr_t address) {
        FILE *maps = std::fopen("/proc/self/maps", "re");
        if (!maps) return -1;
        char line[1024], permissions[5];
        unsigned long begin = 0, end = 0;
        int protection = -1;
        while (std::fgets(line, sizeof(line), maps)) {
            if (std::sscanf(line, "%lx-%lx %4s", &begin, &end, permissions) != 3) continue;
            if (address < begin || address >= end) continue;
            protection = (permissions[0] == 'r' ? PROT_READ : 0) |
                         (permissions[1] == 'w' ? PROT_WRITE : 0) |
                         (permissions[2] == 'x' ? PROT_EXEC : 0);
            break;
        }
        std::fclose(maps);
        return protection;
    }

    bool ensure_native_page_guard(const NativeApiEntries *api) {
        if (!native_page_size()) return false;
        if (guard_installed) return true;
        if (!api || !api->hook_func || !api->unhook_func) return false;
        void *target = dlsym(RTLD_DEFAULT, "madvise");
        if (!target || !protect_page(reinterpret_cast<uintptr_t>(target)) ||
            !protect_page(reinterpret_cast<uintptr_t>(target) + 31))
            return false;
        // Let the backend publish backup directly, before its replacement can run.
        if (api->hook_func(target, reinterpret_cast<void *>(guarded_madvise), &madvise_backup) !=
            0)
            return false;
        if (!madvise_backup) {
            api->unhook_func(target);
            return false;
        }
        guard_installed = true;
        return true;
    }

    bool protect_native_range(uintptr_t address, size_t length) {
        if (!native_page_size()) return false;
        if (!address || !length || length > UINTPTR_MAX - address) return false;
        const uintptr_t end = address + length - 1;
        for (uintptr_t page = address & ~(page_size - 1);;) {
            if (!protect_page(page)) return false;
            if (end - page < page_size) return true;
            page += page_size;
        }
    }
}
