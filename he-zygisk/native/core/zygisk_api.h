/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Self-contained Zygisk API v4 C++20 ABI declaration for HyperEnhanced.
 * Compatible with Magisk Zygisk, Zygisk Next, and ReZygisk (API v4).
 */
#pragma once

#include <jni.h>
#include <sys/types.h>
#include <cstdint>

#define HE_ZYGISK_API_VERSION 4

namespace he::zygisk {

struct Api;
class ModuleBase;

enum Option : int {
    FORCE_DENYLIST_UNMOUNT = 0,
    DLCLOSE_MODULE_LIBRARY = 1,
};

enum StateFlag : uint32_t {
    PROCESS_GRANTED_ROOT = (1u << 0),
    PROCESS_ON_DENYLIST = (1u << 1),
};

struct AppSpecializeArgs {
    // Required arguments (guaranteed non-null by Zygisk runtime).
    jint &uid;
    jint &gid;
    jintArray &gids;
    jint &runtime_flags;
    jobjectArray &rlimits;
    jint &mount_external;
    jstring &se_info;
    jstring &nice_name;
    jstring &instruction_set;
    jstring &app_data_dir;

    // Optional arguments (may be nullptr depending on Android API level).
    jintArray *const fds_to_ignore;
    jboolean *const is_child_zygote;
    jboolean *const is_top_app;
    jobjectArray *const pkg_data_info_list;
    jobjectArray *const whitelisted_data_info_list;
    jboolean *const mount_data_dirs;
    jboolean *const mount_storage_dirs;
    jboolean *const mount_sysprop_overrides;

    AppSpecializeArgs() = delete;
};

struct ServerSpecializeArgs {
    jint &uid;
    jint &gid;
    jintArray &gids;
    jint &runtime_flags;
    jlong &permitted_capabilities;
    jlong &effective_capabilities;

    ServerSpecializeArgs() = delete;
};

namespace internal {

struct module_abi {
    long api_version;
    ModuleBase *impl;

    void (*preAppSpecialize)(ModuleBase *, AppSpecializeArgs *);
    void (*postAppSpecialize)(ModuleBase *, const AppSpecializeArgs *);
    void (*preServerSpecialize)(ModuleBase *, ServerSpecializeArgs *);
    void (*postServerSpecialize)(ModuleBase *, const ServerSpecializeArgs *);

    explicit module_abi(ModuleBase *module);
};

struct api_table {
    void *impl;
    bool (*registerModule)(api_table *, module_abi *);

    void (*hookJniNativeMethods)(JNIEnv *, const char *, JNINativeMethod *, int);
    void (*pltHookRegister)(dev_t, ino_t, const char *, void *, void **);
    bool (*exemptFd)(int);
    bool (*pltHookCommit)();
    int (*connectCompanion)(void * /* impl */);
    void (*setOption)(void * /* impl */, Option);
    int (*getModuleDir)(void * /* impl */);
    uint32_t (*getFlags)(void * /* impl */);
};

}  // namespace internal

class ModuleBase {
public:
    virtual ~ModuleBase() = default;
    virtual void onLoad(Api *, JNIEnv *) {}
    virtual void preAppSpecialize(AppSpecializeArgs *) {}
    virtual void postAppSpecialize(const AppSpecializeArgs *) {}
    virtual void preServerSpecialize(ServerSpecializeArgs *) {}
    virtual void postServerSpecialize(const ServerSpecializeArgs *) {}
};

struct Api {
    int connectCompanion() const {
        return tbl && tbl->connectCompanion ? tbl->connectCompanion(tbl->impl) : -1;
    }

    int getModuleDir() const {
        return tbl && tbl->getModuleDir ? tbl->getModuleDir(tbl->impl) : -1;
    }

    void setOption(Option opt) const {
        if (tbl && tbl->setOption) {
            tbl->setOption(tbl->impl, opt);
        }
    }

    uint32_t getFlags() const {
        return tbl && tbl->getFlags ? tbl->getFlags(tbl->impl) : 0u;
    }

    bool exemptFd(int fd) const {
        return tbl && tbl->exemptFd ? tbl->exemptFd(fd) : false;
    }

    void hookJniNativeMethods(JNIEnv *env, const char *className,
                              JNINativeMethod *methods, int numMethods) const {
        if (tbl && tbl->hookJniNativeMethods) {
            tbl->hookJniNativeMethods(env, className, methods, numMethods);
        }
    }

    void pltHookRegister(dev_t dev, ino_t inode, const char *symbol,
                         void *newFunc, void **oldFunc) const {
        if (tbl && tbl->pltHookRegister) {
            tbl->pltHookRegister(dev, inode, symbol, newFunc, oldFunc);
        }
    }

    bool pltHookCommit() const {
        return tbl && tbl->pltHookCommit ? tbl->pltHookCommit() : false;
    }

    internal::api_table *tbl;
};

namespace internal {

inline module_abi::module_abi(ModuleBase *module)
    : api_version(HE_ZYGISK_API_VERSION),
      impl(module),
      preAppSpecialize([](ModuleBase *m, AppSpecializeArgs *args) { m->preAppSpecialize(args); }),
      postAppSpecialize([](ModuleBase *m, const AppSpecializeArgs *args) { m->postAppSpecialize(args); }),
      preServerSpecialize([](ModuleBase *m, ServerSpecializeArgs *args) { m->preServerSpecialize(args); }),
      postServerSpecialize([](ModuleBase *m, const ServerSpecializeArgs *args) { m->postServerSpecialize(args); }) {}

}  // namespace internal

}  // namespace he::zygisk
