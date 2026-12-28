#pragma once

#include <cstdint>

#include "llvm/ADT/ArrayRef.h"
#include "llvm/ADT/StringRef.h"

namespace flint {

class Reader {
public:
    Reader(const uint8_t* data, uint64_t size)
        : cursor_(reinterpret_cast<const uint32_t*>(data)), end_(cursor_ + size / 4) {}

    uint32_t word() {
        if (cursor_ == end_) {
            failed_ = true;
            return 0;
        }
        return *cursor_++;
    }

    llvm::ArrayRef<uint32_t> words(uint32_t count) {
        if (count > static_cast<uint64_t>(end_ - cursor_)) {
            failed_ = true;
            return {};
        }
        llvm::ArrayRef<uint32_t> result(cursor_, count);
        cursor_ += count;
        return result;
    }

    llvm::StringRef bytes(uint32_t length) {
        auto storage = words((length + 3) / 4);
        if (failed_) return {};
        return {reinterpret_cast<const char*>(storage.data()), length};
    }

    llvm::StringRef string() { return bytes(word()); }

    bool failed() const { return failed_; }

private:
    const uint32_t* cursor_;
    const uint32_t* end_;
    bool failed_ = false;
};

}
