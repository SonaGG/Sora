#include <windows.h>

#include "Platform.h"
#include "World.h"

extern "C" {

__thread sora::Thread sora_thread = {};

ULONG _tls_index = 0;

__attribute__((section(".tls"), used)) char _tls_start[8] = {};
__attribute__((section(".tls$ZZZ"), used)) char _tls_end[8] = {};

void NTAPI sora_end_thread(void*, DWORD reason, void*) {
    if (reason == DLL_THREAD_DETACH) sora::world.detach();
}

char __mingw_module_is_dll = 0;

__attribute__((section(".CRT$XLA"), used)) const PIMAGE_TLS_CALLBACK sora_first_callback = nullptr;
__attribute__((section(".CRT$XLY"), used)) const PIMAGE_TLS_CALLBACK sora_thread_callback = sora_end_thread;
__attribute__((section(".CRT$XLZ"), used)) const PIMAGE_TLS_CALLBACK sora_last_callback = nullptr;

extern const IMAGE_TLS_DIRECTORY64 _tls_used;
__attribute__((used)) const IMAGE_TLS_DIRECTORY64 _tls_used = {
    reinterpret_cast<ULONGLONG>(&_tls_start), reinterpret_cast<ULONGLONG>(&_tls_end), reinterpret_cast<ULONGLONG>(&_tls_index),
    reinterpret_cast<ULONGLONG>(&sora_first_callback + 1), 0, 0,
};

}

namespace sora {

void detachWhenThreadEnds() {}

}
