#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

class BigNumber {
public:
    explicit BigNumber(uint64_t value) : size_(1) { limbs_[0] = value; }

    void multiplyAdd(uint64_t factor, uint64_t addend);
    void multiplyByPowerOfFive(int exponent);
    void shiftLeft(size_t bits);
    int compare(const BigNumber& other) const;

private:
    static constexpr size_t kCapacity = 48;

    size_t size_;
    uint64_t limbs_[kCapacity];
};

}
