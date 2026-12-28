#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

struct TraceFrame {
    const char* owner;
    const char* name;
    const char* file;
    uint32_t line;
};

class TraceFrames {
public:
    explicit TraceFrames(uintptr_t returnAddress);

    bool next(TraceFrame& frame);
    size_t count() const;

private:
    const uint8_t* scopes_ = nullptr;
    const char* strings_ = nullptr;
    uint32_t scope_ = 0;
    uint32_t line_ = 0;
};

}
