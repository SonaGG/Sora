#include "ForeignStrings.h"

#include "Foundation.h"
#include "Heap.h"
#include "LiteralCache.h"
#include "Message.h"
#include "Selectors.h"

namespace sora {

namespace {

constexpr uint64_t kLatinEncoding = 5;
constexpr size_t kInlineUnits = 256;

struct Range {
    uint64_t location;
    uint64_t length;
};

bool isLiteral(String* string) { return !heap.contains(string) && reinterpret_cast<uintptr_t>(string) < kImageLimit; }

}

String* readString(id string) {
    char16_t units[kInlineUnits];
    auto length = send<uint64_t>(string, selectors.length);
    auto* buffer = length <= kInlineUnits ? units : static_cast<char16_t*>(allocateNative(length * sizeof(char16_t)));
    if (!buffer) fail("out of memory");
    send<void>(string, selectors.getCharacters, buffer, Range{0, length});
    auto* result = String::fromUnits(buffer, length);
    if (buffer != units) freeNative(buffer);
    return result;
}

id createForeignString(String* string) {
    auto* empty = objc_alloc(foundation.string);
    if (string->isWide) return send(empty, selectors.initWithCharacters, string->wide(), uint64_t{string->length()});
    return send(empty, selectors.initWithBytes, string->narrow(), uint64_t{string->length()}, kLatinEncoding);
}

id toForeignString(String* string) { return isLiteral(string) ? literalCache.find(string) : createForeignString(string); }

}
