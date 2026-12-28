#include <windows.h>

#include "Platform.h"
#include "Threading.h"

__asm__(".section .drectve,\"yni\"\n.ascii \" -defaultlib:ntdll\"\n.text\n");

extern "C" {

NTSYSAPI LONG NTAPI RtlWaitOnAddress(const void* address, const void* value, SIZE_T size, const LARGE_INTEGER* timeout);
NTSYSAPI void NTAPI RtlWakeAddressSingle(const void* address);
NTSYSAPI void NTAPI RtlWakeAddressAll(const void* address);

}

namespace sora {

namespace {

constexpr int64_t kTick = 100;
constexpr LONG kTimeout = 0x102;

struct Start {
    void (*routine)(void*);
    void* argument;
};

DWORD WINAPI run(void* parameter) {
    auto start = *static_cast<Start*>(parameter);
    freeNative(parameter);
    start.routine(start.argument);
    return 0;
}

}

bool waitWhileEqual(const uint32_t* address, uint32_t value, int64_t nanoseconds) {
    LARGE_INTEGER limit;
    limit.QuadPart = -(nanoseconds + kTick - 1) / kTick;
    return RtlWaitOnAddress(address, &value, sizeof(value), nanoseconds < 0 ? nullptr : &limit) != kTimeout;
}

void wakeOne(const uint32_t* address) { RtlWakeAddressSingle(address); }

void wakeAll(const uint32_t* address) { RtlWakeAddressAll(address); }

void yieldProcessor() { SwitchToThread(); }

void prepareSynchronization() {}

void synchronizeProcessors() { FlushProcessWriteBuffers(); }

bool startThread(void (*routine)(void*), void* argument) {
    auto* start = static_cast<Start*>(allocateNative(sizeof(Start)));
    *start = {routine, argument};
    auto thread = CreateThread(nullptr, 0, run, start, 0, nullptr);
    if (!thread) {
        freeNative(start);
        return false;
    }
    CloseHandle(thread);
    return true;
}

}
