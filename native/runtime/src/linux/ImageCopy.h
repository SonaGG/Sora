#pragma once

#include <link.h>

#include <cstdint>

namespace sora {

class ImageCopy {
public:
    explicit ImageCopy(const ElfW(Ehdr)& header);

    uintptr_t place();

private:
    void reserveImage();
    void mapSegment(const ElfW(Phdr)& segment, int file);
    void readDynamicSection();
    void relocate();
    void resolveAddresses();
    void registerFrames();
    void redirect(ElfW(Sxword) array, size_t size);

    uintptr_t addressOf(ElfW(Addr) value) const { return value >= base_ ? value : base_ + value; }
    uintptr_t moved(uintptr_t address) const { return address - base_ + copy_; }

    uintptr_t base_;
    const ElfW(Phdr)* segments_;
    size_t segmentCount_;
    size_t size_;
    uintptr_t copy_;
    const ElfW(Rela)* relocations_;
    size_t relocationCount_;
};

}
