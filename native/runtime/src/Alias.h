#pragma once

#ifdef __APPLE__
#define SORA_ALIAS(result, name, parameters, target) \
    result name parameters; \
    __asm__(".globl _" #name "\n.private_extern _" #name "\n.set _" #name ", _" #target)
#else
#define SORA_ALIAS(result, name, parameters, target) [[gnu::alias(#target)]] result name parameters
#endif
