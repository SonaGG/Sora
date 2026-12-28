#include "Array.h"
#include "Heap.h"
#include "Platform.h"
#include "ProgramArguments.h"
#include "RootScope.h"
#include "Utf8.h"

namespace sora {

ProgramArguments programArguments;

String* programName() { return programArguments.count ? decodeText(programArguments.values[0]) : nullptr; }

}

extern "C" sora::Array* sora_arguments() {
    auto count = static_cast<uint32_t>(sora::programArguments.count > 1 ? sora::programArguments.count - 1 : 0);
    sora::Object* roots[] = {sora::Array::create(sora_array_type, count)};
    sora::RootScope scope(roots, 1);
    for (uint32_t index = 0; index < count; ++index) {
        auto* argument = sora::decodeText(sora::programArguments.values[index + 1]);
        auto* arguments = static_cast<sora::Array*>(roots[0]);
        arguments->elements<sora::CompressedReference>()[index] = sora::compress(argument);
        if (arguments->state & sora::Object::kUnlogged) sora::heap.remember(arguments);
    }
    return static_cast<sora::Array*>(roots[0]);
}
