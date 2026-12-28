#include <windows.h>

#include "Array.h"
#include "CommandLine.h"
#include "Heap.h"
#include "RootScope.h"
#include "String.h"

namespace sora {

namespace {

String* readArgument(CommandLine& line) {
    auto measured = line;
    size_t length = 0;
    char16_t bits = 0;
    measured.next([&](char16_t unit) {
        ++length;
        bits |= unit;
    });
    auto* argument = String::create(length, bits > 0xFF);
    size_t index = 0;
    line.next([&](char16_t unit) { argument->set(index++, unit); });
    return argument;
}

}

}

extern "C" sora::Array* sora_arguments() {
    sora::CommandLine line(reinterpret_cast<const char16_t*>(GetCommandLineW()));
    line.skipProgram();
    auto counted = line;
    uint32_t count = 0;
    for (; counted.hasNext(); ++count) counted.next([](char16_t) {});
    sora::Object* roots[] = {sora::Array::create(sora_array_type, count)};
    sora::RootScope scope(roots, 1);
    for (uint32_t index = 0; line.hasNext(); ++index) {
        auto* argument = sora::readArgument(line);
        auto* arguments = static_cast<sora::Array*>(roots[0]);
        arguments->elements<sora::CompressedReference>()[index] = sora::compress(argument);
        if (arguments->state & sora::Object::kUnlogged) sora::heap.remember(arguments);
    }
    return static_cast<sora::Array*>(roots[0]);
}
