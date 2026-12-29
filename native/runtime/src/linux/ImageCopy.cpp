#include "ImageCopy.h"

#include <dlfcn.h>
#include <fcntl.h>
#include <sys/mman.h>
#include <unistd.h>

#include "Platform.h"

extern "C" {

extern __attribute__((weak)) uint8_t __start_sora_addresses[];
extern __attribute__((weak)) uint8_t __stop_sora_addresses[];
__attribute__((weak)) void __register_frame(void* frames);

}

namespace sora {

namespace {

constexpr uintptr_t kLowest = uintptr_t{1} << 28;
constexpr uintptr_t kHighest = uintptr_t{1} << 32;
constexpr uintptr_t kStep = uintptr_t{1} << 22;

#ifdef __x86_64__
constexpr uint32_t kRelative = R_X86_64_RELATIVE;
#else
constexpr uint32_t kRelative = R_AARCH64_RELATIVE;
#endif

uintptr_t pageOf(uintptr_t address) { return address & -static_cast<uintptr_t>(getpagesize()); }

int protectionOf(const ElfW(Phdr)& segment) {
    return (segment.p_flags & PF_R ? PROT_READ : 0) | (segment.p_flags & PF_W ? PROT_WRITE : 0) | (segment.p_flags & PF_X ? PROT_EXEC : 0);
}

}

ImageCopy::ImageCopy(const ElfW(Ehdr)& header)
    : base_(reinterpret_cast<uintptr_t>(&header)), segments_(reinterpret_cast<const ElfW(Phdr)*>(base_ + header.e_phoff)),
      segmentCount_(header.e_phnum), size_(0), copy_(0), relocations_(nullptr), relocationCount_(0) {}

uintptr_t ImageCopy::place() {
    Dl_info library;
    auto file = dladdr(reinterpret_cast<void*>(base_), &library) ? open(library.dli_fname, O_RDONLY | O_CLOEXEC) : -1;
    reserveImage();
    for (size_t index = 0; index < segmentCount_; ++index) {
        if (segments_[index].p_type == PT_LOAD) mapSegment(segments_[index], file);
    }
    if (file >= 0) close(file);
    readDynamicSection();
    relocate();
    resolveAddresses();
    registerFrames();
    return copy_;
}

void ImageCopy::reserveImage() {
    for (size_t index = 0; index < segmentCount_; ++index) {
        auto& segment = segments_[index];
        if (segment.p_type == PT_LOAD && segment.p_vaddr + segment.p_memsz > size_) size_ = segment.p_vaddr + segment.p_memsz;
    }
    for (auto address = (kHighest - size_) & -kStep; address >= kLowest; address -= kStep) {
        if (!reserveAt(address, size_)) continue;
        copy_ = address;
        return;
    }
    fail("no memory below 4 GB is free for the library");
}

void ImageCopy::mapSegment(const ElfW(Phdr)& segment, int file) {
    auto begin = pageOf(copy_ + segment.p_vaddr);
    auto size = copy_ + segment.p_vaddr + segment.p_memsz - begin;
    auto* target = reinterpret_cast<void*>(begin);
    if (!(segment.p_flags & PF_W) && file >= 0) {
        auto* mapped = mmap(target, size, protectionOf(segment), MAP_PRIVATE | MAP_FIXED, file, static_cast<off_t>(pageOf(segment.p_offset)));
        if (mapped != MAP_FAILED) return;
    }
    if (mprotect(target, size, PROT_READ | PROT_WRITE)) fail("cannot allocate memory for the library");
    __builtin_memcpy(reinterpret_cast<void*>(copy_ + segment.p_vaddr), reinterpret_cast<const void*>(base_ + segment.p_vaddr), segment.p_memsz);
    if (segment.p_flags & PF_W) return;
    __builtin___clear_cache(reinterpret_cast<char*>(begin), reinterpret_cast<char*>(begin + size));
    mprotect(target, size, protectionOf(segment));
}

void ImageCopy::readDynamicSection() {
    ElfW(Sxword) starts = 0;
    ElfW(Sxword) ends = 0;
    size_t startsSize = 0;
    size_t endsSize = 0;
    for (size_t index = 0; index < segmentCount_; ++index) {
        if (segments_[index].p_type != PT_DYNAMIC) continue;
        for (auto* entry = reinterpret_cast<const ElfW(Dyn)*>(base_ + segments_[index].p_vaddr); entry->d_tag != DT_NULL; ++entry) {
            auto value = entry->d_un.d_val;
            if (entry->d_tag == DT_RELA) relocations_ = reinterpret_cast<const ElfW(Rela)*>(addressOf(value));
            if (entry->d_tag == DT_RELASZ) relocationCount_ = value / sizeof(ElfW(Rela));
            if (entry->d_tag == DT_INIT_ARRAY) starts = static_cast<ElfW(Sxword)>(value);
            if (entry->d_tag == DT_INIT_ARRAYSZ) startsSize = value;
            if (entry->d_tag == DT_FINI_ARRAY) ends = static_cast<ElfW(Sxword)>(value);
            if (entry->d_tag == DT_FINI_ARRAYSZ) endsSize = value;
        }
    }
    redirect(starts, startsSize);
    redirect(ends, endsSize);
}

void ImageCopy::redirect(ElfW(Sxword) array, size_t size) {
    auto* entries = reinterpret_cast<uintptr_t*>(addressOf(static_cast<ElfW(Addr)>(array)));
    for (size_t index = 0; index < size / sizeof(uintptr_t); ++index) {
        if (entries[index] - base_ < size_) entries[index] = moved(entries[index]);
    }
}

void ImageCopy::relocate() {
    for (size_t index = 0; index < relocationCount_; ++index) {
        auto& relocation = relocations_[index];
        if (ELF64_R_TYPE(relocation.r_info) != kRelative) continue;
        *reinterpret_cast<uintptr_t*>(copy_ + relocation.r_offset) = copy_ + static_cast<uintptr_t>(relocation.r_addend);
    }
}

void ImageCopy::resolveAddresses() {
    if (!__start_sora_addresses) return;
    auto end = moved(reinterpret_cast<uintptr_t>(__stop_sora_addresses));
    for (auto entry = moved(reinterpret_cast<uintptr_t>(__start_sora_addresses)); entry < end; entry += sizeof(int32_t)) {
        auto field = entry + static_cast<intptr_t>(*reinterpret_cast<const int32_t*>(entry));
        *reinterpret_cast<uint32_t*>(field) += static_cast<uint32_t>(field);
    }
}

void ImageCopy::registerFrames() {
    if (!__register_frame) return;
    for (size_t index = 0; index < segmentCount_; ++index) {
        if (segments_[index].p_type != PT_GNU_EH_FRAME) continue;
        auto* table = reinterpret_cast<const uint8_t*>(copy_ + segments_[index].p_vaddr);
        int32_t distance;
        __builtin_memcpy(&distance, table + 4, sizeof(distance));
        auto registerFrame = reinterpret_cast<void (*)(void*)>(moved(reinterpret_cast<uintptr_t>(&__register_frame)));
        registerFrame(const_cast<uint8_t*>(table + 4 + distance));
    }
}

}
