#pragma once

#include <mach-o/loader.h>

#include <cstdint>

namespace sora {

class ImageView {
public:
    explicit ImageView(const mach_header_64& header);

    uintptr_t place();

private:
    void reserveImage();
    void mapSegment(const segment_command_64& segment);
    void movePointers();
    void movePointer(uintptr_t address);
    void setProtection(int protection);
    bool isFixed(uintptr_t address);

    template <typename Visit>
    void visitCommands(Visit visit) const;

    const mach_header_64& header_;
    uintptr_t base_;
    uintptr_t slide_ = 0;
    uintptr_t distance_ = 0;
    size_t size_ = 0;
    const segment_command_64* segments_[16] = {};
    uint32_t segmentCount_ = 0;
    const segment_command_64* contents_ = nullptr;
    const dyld_info_command* information_ = nullptr;
    const section_64* section_ = nullptr;
    bool isFixed_ = false;
};

}
