#pragma once

#include <cstddef>
#include <cstdint>

#include "llvm/ADT/ArrayRef.h"

namespace sora {

class Inflater {
public:
    Inflater(llvm::ArrayRef<uint8_t> input, llvm::MutableArrayRef<uint8_t> output) : input_(input), output_(output) {}

    bool run();

    size_t size() const { return written_; }

private:
    static constexpr unsigned kLongestCode = 15;
    static constexpr unsigned kLiterals = 288;
    static constexpr unsigned kDistances = 32;

    struct Codes {
        uint16_t counts[kLongestCode + 1];
        uint16_t symbols[kLiterals];

        bool assign(llvm::ArrayRef<uint8_t> lengths);
    };

    uint32_t bits(unsigned count);
    int symbol(const Codes& codes);
    bool readBlock();
    bool copyStored();
    bool readFixedCodes();
    bool readDynamicCodes();
    bool expand();
    bool repeat(unsigned lengthSymbol);

    llvm::ArrayRef<uint8_t> input_;
    llvm::MutableArrayRef<uint8_t> output_;
    size_t position_ = 0;
    size_t written_ = 0;
    uint32_t buffer_ = 0;
    unsigned available_ = 0;
    bool isLast_ = false;
    bool failed_ = false;
    Codes literals_;
    Codes distances_;
};

}
