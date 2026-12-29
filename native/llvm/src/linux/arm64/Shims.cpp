#include <cstdint>
#include <new>
#include <sstream>

#include "llvm/Passes/PassBuilder.h"
#include "llvm/Passes/PassPlugin.h"

#define SORA_UNUSED_LIBRARY(name) \
    void name() { __builtin_trap(); }

#define SORA_ATOMIC(name, type, operation, order) \
    type name(type value, type* target) { return operation(target, value, order); }

#define SORA_COMPARE_EXCHANGE(name, type) \
    type name(type expected, type desired, type* target) { \
        __atomic_compare_exchange_n(target, &expected, desired, false, __ATOMIC_ACQ_REL, __ATOMIC_ACQUIRE); \
        return expected; \
    }

llvm::PassPluginLibraryInfo getPollyPluginInfo() {
    return {LLVM_PLUGIN_API_VERSION, "none", "none", [](llvm::PassBuilder&) {}};
}

extern "C" {

SORA_UNUSED_LIBRARY(ZSTD_CCtx_setParameter)
SORA_UNUSED_LIBRARY(ZSTD_compressStream2)
SORA_UNUSED_LIBRARY(ZSTD_createCCtx)
SORA_UNUSED_LIBRARY(ZSTD_freeCCtx)
SORA_UNUSED_LIBRARY(xmlAddChild)
SORA_UNUSED_LIBRARY(xmlCopyNamespace)
SORA_UNUSED_LIBRARY(xmlDocDumpFormatMemoryEnc)
SORA_UNUSED_LIBRARY(xmlDocGetRootElement)
SORA_UNUSED_LIBRARY(xmlDocSetRootElement)
SORA_UNUSED_LIBRARY(xmlFreeDoc)
SORA_UNUSED_LIBRARY(xmlFreeNode)
SORA_UNUSED_LIBRARY(xmlFreeNs)
SORA_UNUSED_LIBRARY(xmlNewDoc)
SORA_UNUSED_LIBRARY(xmlNewNs)
SORA_UNUSED_LIBRARY(xmlNewProp)
SORA_UNUSED_LIBRARY(xmlReadMemory)
SORA_UNUSED_LIBRARY(xmlSetGenericErrorFunc)
SORA_UNUSED_LIBRARY(xmlStrdup)
SORA_UNUSED_LIBRARY(xmlUnlinkNode)

void (*xmlFree)(void*) = nullptr;
char __libc_single_threaded = 0;

SORA_COMPARE_EXCHANGE(__aarch64_cas4_acq_rel, uint32_t)
SORA_COMPARE_EXCHANGE(__aarch64_cas8_acq_rel, uint64_t)
SORA_ATOMIC(__aarch64_ldadd4_acq_rel, uint32_t, __atomic_fetch_add, __ATOMIC_ACQ_REL)
SORA_ATOMIC(__aarch64_ldadd4_relax, uint32_t, __atomic_fetch_add, __ATOMIC_RELAXED)
SORA_ATOMIC(__aarch64_ldadd8_acq_rel, uint64_t, __atomic_fetch_add, __ATOMIC_ACQ_REL)
SORA_ATOMIC(__aarch64_ldadd8_relax, uint64_t, __atomic_fetch_add, __ATOMIC_RELAXED)
SORA_ATOMIC(__aarch64_ldset2_relax, uint16_t, __atomic_fetch_or, __ATOMIC_RELAXED)
SORA_ATOMIC(__aarch64_ldset4_relax, uint32_t, __atomic_fetch_or, __ATOMIC_RELAXED)
SORA_ATOMIC(__aarch64_swp1_acq_rel, uint8_t, __atomic_exchange_n, __ATOMIC_ACQ_REL)
SORA_ATOMIC(__aarch64_swp4_rel, uint32_t, __atomic_exchange_n, __ATOMIC_RELEASE)
SORA_ATOMIC(__aarch64_swp8_acq_rel, uint64_t, __atomic_exchange_n, __ATOMIC_ACQ_REL)

struct AllocationStatistics {
    size_t values[10];
};

AllocationStatistics mallinfo2() { return {}; }

[[noreturn]] void _ZSt28__throw_bad_array_new_lengthv() { __builtin_trap(); }

void _ZNSt7__cxx1119basic_ostringstreamIcSt11char_traitsIcESaIcEEC1Ev(void* stream) { new (stream) std::ostringstream(std::ios::out); }

void _ZNSt7__cxx1118basic_stringstreamIcSt11char_traitsIcESaIcEEC1Ev(void* stream) {
    new (stream) std::stringstream(std::ios::in | std::ios::out);
}

}
