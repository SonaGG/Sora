#include <errno.h>
#include <linux/futex.h>
#include <sys/mman.h>
#include <sys/syscall.h>
#include <time.h>
#include <unistd.h>

#include "Platform.h"
#include "Threading.h"

namespace sora {

namespace {

#ifdef __aarch64__
constexpr int kBarrier = 283;
#else
constexpr int kBarrier = 324;
#endif
constexpr int kPrivateExpedited = 1 << 3;
constexpr int kRegisterPrivateExpedited = 1 << 4;
constexpr int64_t kSecond = 1000000000;

bool isRegistered;

void wake(const uint32_t* address, int count) { syscall(SYS_futex, address, FUTEX_WAKE_PRIVATE, count, nullptr, nullptr, 0); }

void changeProtection() {
#ifdef __aarch64__
    fail("the kernel does not support memory barriers");
#else
    constexpr size_t kPage = 4096;
    alignas(kPage) static uint8_t page[kPage];
    mprotect(page, kPage, PROT_READ | PROT_WRITE);
    __atomic_fetch_add(page, 1, __ATOMIC_SEQ_CST);
    mprotect(page, kPage, PROT_READ);
#endif
}

}

void prepareSynchronization() {
    if (!isRegistered) isRegistered = syscall(kBarrier, kRegisterPrivateExpedited, 0) == 0;
}

void synchronizeProcessors() {
    prepareSynchronization();
    if (!isRegistered || syscall(kBarrier, kPrivateExpedited, 0)) changeProtection();
}

bool waitWhileEqual(const uint32_t* address, uint32_t value, int64_t nanoseconds) {
    timespec limit{nanoseconds / kSecond, nanoseconds % kSecond};
    auto result = syscall(SYS_futex, address, FUTEX_WAIT_PRIVATE, value, nanoseconds < 0 ? nullptr : &limit, nullptr, 0);
    return result == 0 || errno != ETIMEDOUT;
}

void wakeOne(const uint32_t* address) { wake(address, 1); }

void wakeAll(const uint32_t* address) { wake(address, __INT_MAX__); }

}
