#include "Heap.h"
#include "ManagedReferences.h"
#include "ObjectiveApi.h"
#include "Outside.h"

namespace sora {

namespace {

struct BlockDescriptor {
    uint64_t reserved;
    uint64_t size;
    void (*copy)(void* target, const void* source);
    void (*dispose)(const void* block);
    const char* signature;
};

struct Block {
    void* isa;
    int32_t flags;
    int32_t reserved;
    void* invoke;
    const BlockDescriptor* descriptor;
    ReferenceSlot* target;
    BlockDescriptor ownDescriptor;
};

static_assert(offsetof(Block, invoke) == 16 && offsetof(Block, target) == 32);

constexpr int32_t kSingleReference = 2;
constexpr int32_t kNeedsFree = 1 << 24;
constexpr int32_t kHasCopyAndDispose = 1 << 25;
constexpr int32_t kHasSignature = 1 << 30;

void copyBlock(void*, const void*) {}

void disposeBlock(const void* block) { heap.references().dispose(static_cast<const Block*>(block)->target); }

}

}

extern "C" {

void* sora_objc_block(sora::Object* function, void* invoke, const char* encoding) {
    if (!function) return nullptr;
    auto* block = static_cast<sora::Block*>(sora::allocateNative(sizeof(sora::Block)));
    if (!block) sora::fail("out of memory");
    block->isa = _NSConcreteMallocBlock;
    block->flags = sora::kNeedsFree | sora::kHasCopyAndDispose | sora::kHasSignature | sora::kSingleReference;
    block->invoke = invoke;
    block->descriptor = &block->ownDescriptor;
    block->target = sora::heap.references().create(function, 1);
    block->ownDescriptor = {0, sizeof(sora::Block), sora::copyBlock, sora::disposeBlock, encoding};
    return block;
}

sora::Object* sora_objc_block_target(void* block) { return sora::targetOf(static_cast<sora::Block*>(block)->target); }

void* sora_objc_block_copy(void* block) {
    if (!block) return nullptr;
    void* copy;
    sora::outside([&] { copy = _Block_copy(block); });
    return copy;
}

void* Kotlin_Block_copy(void* block) { return sora_objc_block_copy(block); }

}
