#include <stdlib.h>
#include <sys/resource.h>
#include <time.h>
#include <unistd.h>

#include "Platform.h"
#include "Utf8.h"

namespace sora {

namespace {

int64_t nanoseconds(clockid_t clock) {
    timespec time;
    clock_gettime(clock, &time);
    return int64_t{time.tv_sec} * 1000000000 + time.tv_nsec;
}

}

int64_t monotonicNanoseconds() { return nanoseconds(CLOCK_MONOTONIC); }

int64_t systemNanoseconds() { return nanoseconds(CLOCK_REALTIME); }

String* processorLimit() { return decodeText(getenv("KOTLIN_NATIVE_AVAILABLE_PROCESSORS")); }

int64_t peakResidentBytes() {
#ifdef __APPLE__
    constexpr int64_t kUnit = 1;
#else
    constexpr int64_t kUnit = 1024;
#endif
    rusage usage;
    return getrusage(RUSAGE_SELF, &usage) ? 0 : int64_t{usage.ru_maxrss} * kUnit;
}

int processorCount() { return static_cast<int>(sysconf(_SC_NPROCESSORS_ONLN)); }

}
