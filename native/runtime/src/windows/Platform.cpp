#include <windows.h>

#include "Platform.h"

namespace sora {

namespace {

constexpr uintptr_t kFirstCandidate = 0x10000000;
constexpr uintptr_t kCandidateStep = 0x4000000;

const IMAGE_NT_HEADERS64* imageHeaders() {
    auto* base = reinterpret_cast<const uint8_t*>(GetModuleHandleW(nullptr));
    return reinterpret_cast<const IMAGE_NT_HEADERS64*>(base + reinterpret_cast<const IMAGE_DOS_HEADER*>(base)->e_lfanew);
}

void writeAll(HANDLE target, const char* text, size_t length) {
    while (length) {
        DWORD written;
        if (!WriteFile(target, text, static_cast<DWORD>(length), &written, nullptr)) return;
        text += written;
        length -= written;
    }
}

bool startsWith(const BYTE* text, const char* prefix) {
    for (size_t index = 0; prefix[index]; ++index) {
        if (text[index] != static_cast<BYTE>(prefix[index])) return false;
    }
    return true;
}

}

void* reserve(size_t size) { return VirtualAlloc(nullptr, size, MEM_RESERVE, PAGE_NOACCESS); }

void* reserveLow(size_t size, uintptr_t limit) {
    for (uintptr_t address = kFirstCandidate; address + size <= limit; address += kCandidateStep) {
        if (auto* memory = VirtualAlloc(reinterpret_cast<void*>(address), size, MEM_RESERVE, PAGE_NOACCESS)) return memory;
    }
    return nullptr;
}

bool commit(void* address, size_t size) { return VirtualAlloc(address, size, MEM_COMMIT, PAGE_READWRITE) != nullptr; }

void decommit(void* address, size_t size) { VirtualFree(address, size, MEM_DECOMMIT); }

void writeOutput(const char* text, size_t length) {
    static HANDLE output;
    if (!output) {
        output = GetStdHandle(STD_OUTPUT_HANDLE);
        SetConsoleOutputCP(CP_UTF8);
    }
    writeAll(output, text, length);
}

void writeError(const char* text, size_t length) { writeAll(GetStdHandle(STD_ERROR_HANDLE), text, length); }

void exitProcess(int code) { ExitProcess(static_cast<UINT>(code)); }

void fail(const char* message) {
    writeError(message, static_cast<size_t>(lstrlenA(message)));
    writeError("\n", 1);
    ExitProcess(kFailureCode);
}

namespace {

ByteRange section(const char* name) {
    auto* base = reinterpret_cast<const uint8_t*>(GetModuleHandleW(nullptr));
    auto* headers = imageHeaders();
    auto* section = IMAGE_FIRST_SECTION(headers);
    for (WORD index = 0; index < headers->FileHeader.NumberOfSections; ++index, ++section) {
        if (startsWith(section->Name, name)) {
            auto* begin = base + section->VirtualAddress;
            return {begin, begin + section->Misc.VirtualSize};
        }
    }
    return {nullptr, nullptr};
}

}

ByteRange stackMapSection() { return section(".gcmaps"); }

ByteRange traceSection() { return section(".traces"); }

size_t captureFrames(uintptr_t* addresses, size_t capacity) {
    auto begin = reinterpret_cast<uintptr_t>(GetModuleHandleW(nullptr));
    auto count = RtlCaptureStackBackTrace(1, static_cast<DWORD>(capacity), reinterpret_cast<void**>(addresses), nullptr);
    size_t kept = 0;
    for (size_t index = 0; index < count; ++index) {
        if (addresses[index] - begin < imageEnd() - begin) addresses[kept++] = addresses[index];
    }
    return kept;
}

uintptr_t imageEnd() {
    return reinterpret_cast<uintptr_t>(GetModuleHandleW(nullptr)) + imageHeaders()->OptionalHeader.SizeOfImage;
}

int64_t monotonicNanoseconds() {
    LARGE_INTEGER counter;
    LARGE_INTEGER frequency;
    QueryPerformanceCounter(&counter);
    QueryPerformanceFrequency(&frequency);
    auto seconds = counter.QuadPart / frequency.QuadPart;
    auto rest = counter.QuadPart % frequency.QuadPart;
    return seconds * 1000000000 + rest * 1000000000 / frequency.QuadPart;
}

}
