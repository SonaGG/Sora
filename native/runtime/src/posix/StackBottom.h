#pragma once

#ifdef __APPLE__
extern "C" void sora_run_first(void (*routine)(void*), void* argument);
#else
inline void sora_run_first(void (*routine)(void*), void* argument) { routine(argument); }
#endif
