#include <windows.h>

#include "Thread.h"

extern "C" {

__thread sora::Thread sora_thread = {};

ULONG _tls_index = 0;

__attribute__((section(".tls"), used)) char _tls_start[8] = {};
__attribute__((section(".tls$ZZZ"), used)) char _tls_end[8] = {};

extern const IMAGE_TLS_DIRECTORY64 _tls_used;
__attribute__((used)) const IMAGE_TLS_DIRECTORY64 _tls_used = {
    reinterpret_cast<ULONGLONG>(&_tls_start), reinterpret_cast<ULONGLONG>(&_tls_end), reinterpret_cast<ULONGLONG>(&_tls_index), 0, 0, 0,
};

}
