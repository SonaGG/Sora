#pragma once

#include <mach-o/loader.h>

#include <cstddef>
#include <cstdint>

namespace sora {

class PointerPositions {
public:
    PointerPositions(const uint8_t* begin, size_t size) : cursor_(begin), end_(begin + size) {}

    template <typename SegmentAddress, typename Visit>
    void visit(SegmentAddress segmentAddress, Visit visit) {
        uintptr_t address = 0;
        while (cursor_ < end_) {
            auto immediate = static_cast<uint8_t>(*cursor_ & REBASE_IMMEDIATE_MASK);
            uint64_t count = 0;
            uint64_t skipped = 0;
            switch (*cursor_++ & REBASE_OPCODE_MASK) {
                case REBASE_OPCODE_DONE: return;
                case REBASE_OPCODE_SET_SEGMENT_AND_OFFSET_ULEB: address = segmentAddress(immediate) + next(); break;
                case REBASE_OPCODE_ADD_ADDR_ULEB: address += next(); break;
                case REBASE_OPCODE_ADD_ADDR_IMM_SCALED: address += immediate * sizeof(uintptr_t); break;
                case REBASE_OPCODE_DO_REBASE_IMM_TIMES: count = immediate; break;
                case REBASE_OPCODE_DO_REBASE_ULEB_TIMES: count = next(); break;
                case REBASE_OPCODE_DO_REBASE_ADD_ADDR_ULEB:
                    count = 1;
                    skipped = next();
                    break;
                case REBASE_OPCODE_DO_REBASE_ULEB_TIMES_SKIPPING_ULEB:
                    count = next();
                    skipped = next();
                    break;
                default: break;
            }
            for (; count; --count, address += sizeof(uintptr_t) + skipped) visit(address);
        }
    }

private:
    [[gnu::noinline]] uint64_t next() {
        uint64_t value = 0;
        unsigned shift = 0;
        uint8_t byte;
        do {
            byte = *cursor_++;
            value |= uint64_t{byte & 0x7Fu} << shift;
            shift += 7;
        } while (byte & 0x80);
        return value;
    }

    const uint8_t* cursor_;
    const uint8_t* end_;
};

}
