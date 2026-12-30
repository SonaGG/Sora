#pragma once

#include <initializer_list>

#include "../src/Array.h"
#include "../src/CodeUnits.h"
#include "../src/RootScope.h"
#include "../src/String.h"

extern "C" {

void sora_test_run(void (*action)(void*), void* context);
[[noreturn]] void sora_test_abandon();

}

namespace sora::test {

enum class Thrown { kNothing, kArrayIndexOutOfBounds, kCharacterCoding, kIllegalArgument, kIllegalState, kIndexOutOfBounds, kOutOfMemory };

void expect(bool condition, const char* file, int line);

template <typename T>
class Handle {
public:
    explicit Handle(T* value) : object_(value), scope_(&object_, 1) {}
    T* get() const { return static_cast<T*>(object_); }
    operator T*() const { return get(); }
    T* operator->() const { return get(); }

private:
    Object* object_;
    RootScope scope_;
};

template <size_t N>
String* text(const char16_t (&units)[N]) {
    return String::fromUnits(units, N - 1);
}

template <size_t N>
bool matches(String* string, const char16_t (&units)[N]) {
    if (string->length() != N - 1 || string->isWide != !fitsNarrow(units, N - 1)) return false;
    for (size_t index = 0; index < N - 1; ++index) {
        if (string->at(index) != units[index]) return false;
    }
    return true;
}

template <typename T>
Array* arrayOf(TypeInfo& type, std::initializer_list<T> values) {
    auto* array = Array::create(type, static_cast<uint32_t>(values.size()));
    size_t index = 0;
    for (auto value : values) array->elements<T>()[index++] = value;
    return array;
}

template <typename T>
bool contains(Array* array, std::initializer_list<T> values) {
    if (array->count != values.size()) return false;
    size_t index = 0;
    for (auto value : values) {
        if (array->elements<T>()[index++] != value) return false;
    }
    return true;
}

extern Thrown thrown;

template <typename Action>
Thrown catching(Action action) {
    auto* roots = sora_thread.roots;
    thrown = Thrown::kNothing;
    sora_test_run([](void* context) { (*static_cast<Action*>(context))(); }, &action);
    sora_thread.roots = roots;
    return thrown;
}

void testArrays();
void testMemory();
void testStrings();
void testUtf8();
void testNumbers();
void testDecompositions();
void testMath();
void testSystem();
void testCommandLine();
void testPinning();
void testLargeObjects();
void testYoungLog();
void testNursery();
void testForeignStack();
void testReferenceTable();
void testThreads();
void testVectorLevels();

}

#define EXPECT(condition) sora::test::expect(condition, __FILE__, __LINE__)
