#include <errno.h>
#include <mach/mach.h>

#include "Platform.h"
#include "Threading.h"

extern "C" {

#include <mach/thread_state.h>

int __ulock_wait(uint32_t operation, void* address, uint64_t value, uint32_t microseconds);
int __ulock_wake(uint32_t operation, void* address, uint64_t value);

}

namespace sora {

namespace {

constexpr uint32_t kCompareAndWait = 1;
constexpr uint32_t kEveryWaiter = 0x100;
constexpr uint32_t kReturnsError = 0x01000000;
constexpr int64_t kMicrosecond = 1000;
constexpr uint32_t kRegisterCapacity = 128;

void interrupt(thread_act_t thread) {
    uintptr_t stackPointer;
    uintptr_t registers[kRegisterCapacity];
    size_t count = kRegisterCapacity;
    thread_get_register_pointer_values(thread, &stackPointer, &count, registers);
}

uint32_t limitOf(int64_t nanoseconds) {
    if (nanoseconds < 0) return 0;
    auto microseconds = nanoseconds / kMicrosecond + 1;
    return microseconds < UINT32_MAX ? static_cast<uint32_t>(microseconds) : UINT32_MAX;
}

}

void prepareSynchronization() {}

void synchronizeProcessors() {
    thread_act_array_t threads;
    mach_msg_type_number_t count;
    if (task_threads(mach_task_self(), &threads, &count) != KERN_SUCCESS) fail("cannot list the threads");
    for (mach_msg_type_number_t index = 0; index < count; ++index) {
        interrupt(threads[index]);
        mach_port_deallocate(mach_task_self(), threads[index]);
    }
    vm_deallocate(mach_task_self(), reinterpret_cast<vm_address_t>(threads), count * sizeof(thread_act_t));
}

bool waitWhileEqual(const uint32_t* address, uint32_t value, int64_t nanoseconds) {
    return __ulock_wait(kCompareAndWait | kReturnsError, const_cast<uint32_t*>(address), value, limitOf(nanoseconds)) != -ETIMEDOUT;
}

void wakeOne(const uint32_t* address) { __ulock_wake(kCompareAndWait | kReturnsError, const_cast<uint32_t*>(address), 0); }

void wakeAll(const uint32_t* address) {
    __ulock_wake(kCompareAndWait | kReturnsError | kEveryWaiter, const_cast<uint32_t*>(address), 0);
}

}
