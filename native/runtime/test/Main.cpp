#include "../src/OutputBuffer.h"
#include "../src/Platform.h"
#include "TestSupport.h"

extern "C" void sora_set_stress(bool enabled);

namespace sora::test {

Thrown thrown;

namespace {

int checks;
int failures;

[[noreturn]] void raise(Thrown kind) {
    thrown = kind;
    sora_test_abandon();
}

void appendNumber(OutputBuffer& output, int value) {
    if (value >= 10) appendNumber(output, value / 10);
    output.append(static_cast<uint32_t>('0' + value % 10));
}

void runAll() {
    testMemory();
    testArrays();
    testStrings();
    testUtf8();
    testNumbers();
    testDecompositions();
    testMath();
    testSystem();
    testCommandLine();
    testPinning();
    testLargeObjects();
    testYoungLog();
    testNursery();
    testForeignStack();
    testReferenceTable();
    testThreads();
#ifdef __x86_64__
    testVectorLevels();
#endif
}

}

void expect(bool condition, const char* file, int line) {
    ++checks;
    if (condition) return;
    ++failures;
    OutputBuffer output(writeOutput);
    output.append(file);
    output.append(":");
    appendNumber(output, line);
    output.append(" failed\n");
}

}

extern "C" {

void sora_throw_array_index_out_of_bounds_exception() { sora::test::raise(sora::test::Thrown::kArrayIndexOutOfBounds); }
void sora_throw_character_coding_exception() { sora::test::raise(sora::test::Thrown::kCharacterCoding); }
void sora_throw_illegal_argument_exception() { sora::test::raise(sora::test::Thrown::kIllegalArgument); }
void sora_throw_illegal_state_exception() { sora::test::raise(sora::test::Thrown::kIllegalState); }
void sora_throw_index_out_of_bounds_exception() { sora::test::raise(sora::test::Thrown::kIndexOutOfBounds); }
void sora_throw_out_of_memory_error() { sora::test::raise(sora::test::Thrown::kOutOfMemory); }

void sora_main() {
    sora::test::runAll();
    sora_set_stress(true);
    sora::test::runAll();
    {
        sora::OutputBuffer output(sora::writeOutput);
        sora::test::appendNumber(output, sora::test::checks);
        output.append(" checks, ");
        sora::test::appendNumber(output, sora::test::failures);
        output.append(" failures\n");
    }
    sora::exitProcess(sora::test::failures != 0);
}

}
