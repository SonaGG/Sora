#include "BigNumber.h"

#include "PowersOfTen.h"

namespace sora {

void BigNumber::multiplyAdd(uint64_t factor, uint64_t addend) {
    for (size_t index = 0; index < size_; ++index) {
        auto product = static_cast<Wide>(limbs_[index]) * factor + addend;
        limbs_[index] = static_cast<uint64_t>(product);
        addend = static_cast<uint64_t>(product >> 64);
    }
    if (addend) limbs_[size_++] = addend;
}

void BigNumber::multiplyByPowerOfFive(int exponent) {
    for (; exponent > kMaximumSmallPower; exponent -= kMaximumSmallPower) multiplyAdd(kPowersOfFive[kMaximumSmallPower], 0);
    multiplyAdd(kPowersOfFive[exponent], 0);
}

void BigNumber::shiftLeft(size_t bits) {
    multiplyAdd(uint64_t{1} << bits % 64, 0);
    size_t limbs = bits / 64;
    if (!limbs) return;
    for (size_t index = size_; index--;) limbs_[index + limbs] = limbs_[index];
    for (size_t index = 0; index < limbs; ++index) limbs_[index] = 0;
    size_ += limbs;
}

int BigNumber::compare(const BigNumber& other) const {
    if (size_ != other.size_) return size_ < other.size_ ? -1 : 1;
    for (size_t index = size_; index--;) {
        if (limbs_[index] != other.limbs_[index]) return limbs_[index] < other.limbs_[index] ? -1 : 1;
    }
    return 0;
}

}
