#include "Inflater.h"

#include <algorithm>
#include <cstring>

namespace sora {

namespace {

constexpr size_t kHeaderSize = 2;
constexpr uint8_t kDeflate = 8;
constexpr uint8_t kPresetDictionary = 0x20;
constexpr unsigned kEndOfBlock = 256;
constexpr unsigned kFirstLength = 257;
constexpr unsigned kLengthCodes = 19;

constexpr uint16_t kLengthBase[] = {3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258};
constexpr uint8_t kLengthBits[] = {0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0};
constexpr uint16_t kDistanceBase[] = {1,   2,   3,   4,   5,   7,    9,    13,   17,   25,   33,   49,   65,    97,    129,
                                      193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577};
constexpr uint8_t kDistanceBits[] = {0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13};
constexpr uint8_t kLengthOrder[kLengthCodes] = {16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15};

}

bool Inflater::Codes::assign(llvm::ArrayRef<uint8_t> lengths) {
    std::fill(std::begin(counts), std::end(counts), uint16_t{0});
    for (auto length : lengths) ++counts[length];
    int unused = 1;
    for (unsigned length = 1; length <= kLongestCode; ++length) {
        unused = unused * 2 - counts[length];
        if (unused < 0) return false;
    }
    uint16_t offsets[kLongestCode + 1] = {};
    for (unsigned length = 1; length < kLongestCode; ++length) offsets[length + 1] = static_cast<uint16_t>(offsets[length] + counts[length]);
    for (size_t index = 0; index < lengths.size(); ++index) {
        if (lengths[index]) symbols[offsets[lengths[index]]++] = static_cast<uint16_t>(index);
    }
    return true;
}

bool Inflater::run() {
    if (input_.size() < kHeaderSize || (input_[0] & 0xF) != kDeflate || (input_[1] & kPresetDictionary)) return false;
    position_ = kHeaderSize;
    while (!isLast_) {
        if (!readBlock() || failed_) return false;
    }
    return true;
}

uint32_t Inflater::bits(unsigned count) {
    while (available_ < count) {
        if (position_ == input_.size()) {
            failed_ = true;
            return 0;
        }
        buffer_ |= uint32_t{input_[position_++]} << available_;
        available_ += 8;
    }
    auto value = buffer_ & ((uint32_t{1} << count) - 1);
    buffer_ >>= count;
    available_ -= count;
    return value;
}

int Inflater::symbol(const Codes& codes) {
    int code = 0;
    int first = 0;
    int index = 0;
    for (unsigned length = 1; length <= kLongestCode && !failed_; ++length) {
        code |= static_cast<int>(bits(1));
        int count = codes.counts[length];
        if (code - count < first) return codes.symbols[index + code - first];
        index += count;
        first = (first + count) * 2;
        code *= 2;
    }
    failed_ = true;
    return -1;
}

bool Inflater::readBlock() {
    isLast_ = bits(1);
    switch (bits(2)) {
        case 0: return copyStored();
        case 1: return readFixedCodes() && expand();
        case 2: return readDynamicCodes() && expand();
        default: return false;
    }
}

bool Inflater::copyStored() {
    buffer_ = 0;
    available_ = 0;
    auto size = bits(16);
    auto check = bits(16);
    if (failed_ || size != (check ^ 0xFFFF) || size > input_.size() - position_ || size > output_.size() - written_) return false;
    std::memcpy(output_.data() + written_, input_.data() + position_, size);
    position_ += size;
    written_ += size;
    return true;
}

bool Inflater::readFixedCodes() {
    uint8_t lengths[kLiterals];
    std::fill(lengths, lengths + 144, uint8_t{8});
    std::fill(lengths + 144, lengths + 256, uint8_t{9});
    std::fill(lengths + 256, lengths + 280, uint8_t{7});
    std::fill(lengths + 280, lengths + kLiterals, uint8_t{8});
    uint8_t distances[kDistances - 2];
    std::fill(std::begin(distances), std::end(distances), uint8_t{5});
    return literals_.assign(lengths) && distances_.assign(distances);
}

bool Inflater::readDynamicCodes() {
    size_t literalCount = bits(5) + kFirstLength;
    size_t distanceCount = bits(5) + 1;
    size_t codeCount = bits(4) + 4;
    uint8_t lengths[kLiterals + kDistances] = {};
    for (size_t index = 0; index < codeCount; ++index) lengths[kLengthOrder[index]] = static_cast<uint8_t>(bits(3));
    if (literalCount > kLiterals || !literals_.assign({lengths, kLengthCodes})) return false;
    std::fill(std::begin(lengths), std::end(lengths), uint8_t{0});
    for (size_t index = 0; index < literalCount + distanceCount;) {
        auto code = symbol(literals_);
        if (failed_) return false;
        if (code < 16) {
            lengths[index++] = static_cast<uint8_t>(code);
            continue;
        }
        if (code == 16 && !index) return false;
        auto repeated = code == 16 ? lengths[index - 1] : uint8_t{0};
        size_t count = code == 16 ? 3 + bits(2) : code == 17 ? 3 + bits(3) : 11 + bits(7);
        if (index + count > literalCount + distanceCount) return false;
        while (count--) lengths[index++] = repeated;
    }
    return lengths[kEndOfBlock] && literals_.assign({lengths, literalCount}) && distances_.assign({lengths + literalCount, distanceCount});
}

bool Inflater::expand() {
    while (!failed_) {
        auto next = symbol(literals_);
        if (next < 0) return false;
        if (next == kEndOfBlock) return true;
        if (next > static_cast<int>(kEndOfBlock)) {
            if (!repeat(static_cast<unsigned>(next) - kFirstLength)) return false;
        } else if (written_ == output_.size()) {
            return false;
        } else {
            output_[written_++] = static_cast<uint8_t>(next);
        }
    }
    return false;
}

bool Inflater::repeat(unsigned lengthSymbol) {
    if (lengthSymbol >= std::size(kLengthBase)) return false;
    size_t length = kLengthBase[lengthSymbol] + bits(kLengthBits[lengthSymbol]);
    auto distanceSymbol = symbol(distances_);
    if (distanceSymbol < 0 || distanceSymbol >= static_cast<int>(std::size(kDistanceBase))) return false;
    size_t distance = kDistanceBase[distanceSymbol] + bits(kDistanceBits[distanceSymbol]);
    if (failed_ || distance > written_ || length > output_.size() - written_) return false;
    for (; length; --length, ++written_) output_[written_] = output_[written_ - distance];
    return true;
}

}
