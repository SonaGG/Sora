#include <typeinfo>

#define SORA_UNUSED_COMPRESSION(name) \
    void name() { __builtin_trap(); }

extern "C" {

SORA_UNUSED_COMPRESSION(adler32)
SORA_UNUSED_COMPRESSION(adler32_combine)
SORA_UNUSED_COMPRESSION(deflateInit2_)
SORA_UNUSED_COMPRESSION(deflate)
SORA_UNUSED_COMPRESSION(deflateEnd)

bool _ZNSt19_Sp_make_shared_tag5_S_eqERKSt9type_info(const std::type_info&) { return false; }

}
