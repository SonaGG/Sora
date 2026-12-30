#include "../src/Nursery.h"

#include "../src/Platform.h"
#include "TestSupport.h"

namespace sora::test {

namespace {

constexpr size_t kShare = Nursery::kShare;
constexpr int64_t kQuick = 100'000;
constexpr int64_t kSlow = 10'000'000;

void collect(Nursery& nursery, size_t survivingBytes, int64_t pause, size_t threads = 1) {
    nursery.adapt(survivingBytes, pause);
    nursery.resize(threads);
    nursery.clear();
}

void checkGrowth(Nursery& nursery) {
    for (size_t expected : {2 * kShare, 4 * kShare, 8 * kShare, 8 * kShare}) {
        collect(nursery, nursery.size() / 2, kQuick);
        EXPECT(nursery.size() == expected);
    }
}

void checkShrinking(Nursery& nursery) {
    for (int round = 0; round < 100; ++round) collect(nursery, nursery.size() / 8, kQuick);
    EXPECT(nursery.size() == 8 * kShare);
    for (int round = 0; round < 7; ++round) collect(nursery, 0, kQuick);
    EXPECT(nursery.size() == 8 * kShare);
    collect(nursery, 0, kQuick);
    EXPECT(nursery.size() == 4 * kShare);
    for (int round = 0; round < 8; ++round) collect(nursery, nursery.size(), kSlow);
    EXPECT(nursery.size() == 2 * kShare);
    for (int round = 0; round < 100; ++round) collect(nursery, 0, kQuick);
    EXPECT(nursery.size() == kShare);
}

void checkLimits(Nursery& nursery) {
    collect(nursery, 0, kQuick, 3);
    EXPECT(nursery.size() == 3 * kShare);
    nursery.setMinimum(5 * kShare);
    for (int round = 0; round < 100; ++round) collect(nursery, 0, kQuick);
    EXPECT(nursery.size() == 5 * kShare);
}

void checkMemory(Nursery& nursery, uint8_t* memory) {
    memory[nursery.size() - 1] = 1;
    collect(nursery, nursery.size() / 2, kQuick);
    memory[nursery.size() - 1] = 1;
    EXPECT(nursery.size() == 8 * kShare);
}

}

void testNursery() {
    Nursery nursery{};
    auto* memory = static_cast<uint8_t*>(reserve(Nursery::kReservation));
    nursery.initialize(memory);
    EXPECT(nursery.size() == kShare);
    checkGrowth(nursery);
    checkShrinking(nursery);
    checkLimits(nursery);
    checkMemory(nursery, memory);
}

}
