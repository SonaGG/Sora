#include "TraceTable.h"

#include "Platform.h"
#include "VariableLength.h"

namespace sora {

namespace {

struct ObjectHeader {
    uint32_t functionCount;
    uint32_t scopeSize;
    uint32_t stringSize;
};

const uint8_t* align4(const uint8_t* address) {
    return reinterpret_cast<const uint8_t*>((reinterpret_cast<uintptr_t>(address) + 3) & ~uintptr_t{3});
}

}

TraceFrames::TraceFrames(uintptr_t returnAddress) {
    auto section = traceSection();
    const uint8_t* sites = nullptr;
    const uint8_t* end = nullptr;
    uintptr_t start = 0;
    for (auto* cursor = section.begin; cursor + sizeof(ObjectHeader) <= section.end; cursor = align4(cursor)) {
        ObjectHeader header;
        __builtin_memcpy(&header, cursor, sizeof(header));
        auto* scopes = cursor + sizeof(header);
        cursor = scopes + header.scopeSize + header.stringSize;
        for (uint32_t index = 0; index < header.functionCount; ++index) {
            int32_t offset;
            __builtin_memcpy(&offset, cursor, sizeof(offset));
            auto function = reinterpret_cast<uintptr_t>(cursor) + static_cast<intptr_t>(offset);
            cursor += sizeof(offset);
            auto size = readUnsigned(cursor);
            if (function < returnAddress && function > start) {
                start = function;
                sites = cursor;
                end = cursor + size;
                scopes_ = scopes;
                strings_ = reinterpret_cast<const char*>(scopes + header.scopeSize);
            }
            cursor += size;
        }
    }
    uint32_t scope = 0;
    uint32_t line = 0;
    for (auto address = start; sites < end && address < returnAddress;) {
        address += readUnsigned(sites);
        auto code = readSigned(sites);
        line += static_cast<uint32_t>(code >> 1);
        if (code & 1) scope = static_cast<uint32_t>(readUnsigned(sites));
        if (address != returnAddress) continue;
        scope_ = scope;
        line_ = line;
    }
}

bool TraceFrames::next(TraceFrame& frame) {
    if (!scope_) return false;
    auto* cursor = scopes_ + scope_ - 1;
    frame.owner = strings_ + readUnsigned(cursor);
    frame.name = strings_ + readUnsigned(cursor);
    frame.file = strings_ + readUnsigned(cursor);
    frame.line = line_;
    scope_ = static_cast<uint32_t>(readUnsigned(cursor));
    line_ = scope_ ? static_cast<uint32_t>(readUnsigned(cursor)) : 0;
    return true;
}

size_t TraceFrames::count() const {
    auto remaining = *this;
    TraceFrame frame;
    size_t count = 0;
    while (remaining.next(frame)) ++count;
    return count;
}

}
