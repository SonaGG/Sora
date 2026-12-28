#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

struct TraceRange {
    enum Kind : uint32_t { kObjects, kList };

    uint8_t* begin;
    uint8_t* end;
    Kind kind;

    size_t size() const { return static_cast<size_t>(end - begin); }
};

}
