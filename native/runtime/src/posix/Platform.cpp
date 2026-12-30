#include "Platform.h"

#include <errno.h>
#include <stdlib.h>
#include <sys/mman.h>
#include <unistd.h>

#include "ImageAddress.h"

namespace sora {

namespace {

constexpr uintptr_t kFirstCandidate = kReferenceBase + (uintptr_t{1} << 32);
constexpr uintptr_t kCandidateStep = uintptr_t{1} << 26;

#ifdef __linux__
constexpr int kFixedWithoutReplacing = 0x100000;
#else
constexpr int kFixedWithoutReplacing = 0;
#endif

constexpr int kReserved = MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE;

void writeAll(int target, const char* text, size_t length) {
    while (length) {
        auto written = write(target, text, length);
        if (written < 0) {
            if (errno == EINTR) continue;
            return;
        }
        text += written;
        length -= static_cast<size_t>(written);
    }
}

}

bool reserveAt(uintptr_t address, size_t size) {
    auto* wanted = reinterpret_cast<void*>(address);
    auto* memory = mmap(wanted, size, PROT_NONE, kReserved | kFixedWithoutReplacing, -1, 0);
    if (memory == wanted) return true;
    if (memory != MAP_FAILED) munmap(memory, size);
    return false;
}

void* reserve(size_t size) {
    auto* memory = mmap(nullptr, size, PROT_NONE, kReserved, -1, 0);
    return memory == MAP_FAILED ? nullptr : memory;
}

void* reserveLow(size_t size, uintptr_t limit) {
    static uintptr_t candidate = kFirstCandidate;
    for (; candidate + size <= limit; candidate += kCandidateStep) {
        if (!reserveAt(candidate, size)) continue;
        auto* memory = reinterpret_cast<void*>(candidate);
        candidate += (size + kCandidateStep - 1) & ~(kCandidateStep - 1);
        return memory;
    }
    candidate = kFirstCandidate;
    return nullptr;
}

bool commit(void* address, size_t size) {
    auto offset = reinterpret_cast<uintptr_t>(address) % static_cast<uintptr_t>(getpagesize());
    return mprotect(static_cast<uint8_t*>(address) - offset, size + offset, PROT_READ | PROT_WRITE) == 0;
}

void decommit(void* address, size_t size) { mmap(address, size, PROT_NONE, kReserved | MAP_FIXED, -1, 0); }

void writeOutput(const char* text, size_t length) { writeAll(STDOUT_FILENO, text, length); }

void writeError(const char* text, size_t length) { writeAll(STDERR_FILENO, text, length); }

void exitProcess(int code) { exit(code); }

void fail(const char* message) {
    writeError(message, __builtin_strlen(message));
    writeError("\n", 1);
    _exit(kFailureCode);
}

}
