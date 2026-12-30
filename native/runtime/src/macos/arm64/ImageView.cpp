#include "ImageView.h"

#include <mach/mach.h>
#include <mach/mach_vm.h>
#include <stdlib.h>
#include <sys/mman.h>

#include "ImageAddress.h"
#include "Platform.h"
#include "PointerPositions.h"

#pragma clang attribute push(__attribute__((minsize)), apply_to = function)

namespace sora {

namespace {

constexpr uintptr_t kPageSize = 1 << 14;
constexpr const char* kFailure = "cannot move the program to high memory";
constexpr unsigned kAttempts = 1000;
constexpr char kObjectiveSections[] = "__objc_";
constexpr char kStringSection[] = "__cfstring";

bool startsWith(const char* text, const char* start) {
    while (*start && *text == *start) ++text, ++start;
    return !*start;
}

bool isFixedSection(const section_64& section) {
    auto type = section.flags & SECTION_TYPE;
    return type == S_THREAD_LOCAL_VARIABLES || type == S_MOD_INIT_FUNC_POINTERS || startsWith(section.sectname, kObjectiveSections) ||
           startsWith(section.sectname, kStringSection);
}

}

ImageView::ImageView(const mach_header_64& header) : header_(header), base_(reinterpret_cast<uintptr_t>(&header)) {
    visitCommands([this](const load_command& command) {
        if (command.cmd == LC_DYLD_INFO_ONLY) information_ = reinterpret_cast<const dyld_info_command*>(&command);
        if (command.cmd != LC_SEGMENT_64) return;
        auto& segment = reinterpret_cast<const segment_command_64&>(command);
        if (segmentCount_ == sizeof(segments_) / sizeof(*segments_)) fail(kFailure);
        segments_[segmentCount_++] = &segment;
        if (startsWith(segment.segname, SEG_TEXT)) slide_ = base_ - segment.vmaddr;
        if (startsWith(segment.segname, SEG_LINKEDIT)) contents_ = &segment;
    });
    for (uint32_t index = 0; index < segmentCount_; ++index) {
        auto end = segments_[index]->vmaddr + slide_ + segments_[index]->vmsize;
        if (segments_[index]->initprot && end - base_ > size_) size_ = end - base_;
    }
}

template <typename Visit>
void ImageView::visitCommands(Visit visit) const {
    auto* command = reinterpret_cast<const load_command*>(&header_ + 1);
    for (uint32_t index = 0; index < header_.ncmds; ++index) {
        visit(*command);
        command = reinterpret_cast<const load_command*>(reinterpret_cast<const uint8_t*>(command) + command->cmdsize);
    }
}

[[gnu::always_inline]] void ImageView::reserveImage() {
    auto choices = static_cast<uint32_t>(((uintptr_t{1} << 32) - size_) / kPageSize);
    for (unsigned attempt = 0; attempt < kAttempts; ++attempt) {
        mach_vm_address_t address = kImageBase + arc4random_uniform(choices) * kPageSize;
        if (mach_vm_allocate(mach_task_self(), &address, size_, VM_FLAGS_FIXED) != KERN_SUCCESS) continue;
        distance_ = address - base_;
        return;
    }
    fail(kFailure);
}

[[gnu::always_inline]] void ImageView::mapSegment(const segment_command_64& segment) {
    auto source = segment.vmaddr + slide_;
    mach_vm_address_t address = source + distance_;
    vm_prot_t current;
    vm_prot_t maximum;
    auto result = mach_vm_remap(mach_task_self(), &address, segment.vmsize, 0, VM_FLAGS_FIXED | VM_FLAGS_OVERWRITE, mach_task_self(), source, false,
                                &current, &maximum, VM_INHERIT_COPY);
    if (result != KERN_SUCCESS) fail(kFailure);
}

void ImageView::setProtection(int protection) {
    for (uint32_t index = 0; index < segmentCount_; ++index) {
        auto& segment = *segments_[index];
        if (!(segment.flags & SG_READ_ONLY)) continue;
        if (mprotect(reinterpret_cast<void*>(segment.vmaddr + slide_), segment.vmsize, protection)) fail(kFailure);
    }
}

[[gnu::always_inline]] void ImageView::movePointers() {
    auto* positions = reinterpret_cast<const uint8_t*>(contents_->vmaddr + slide_ + information_->rebase_off - contents_->fileoff);
    PointerPositions(positions, information_->rebase_size).visit([this](uint8_t index) { return segments_[index]->vmaddr + slide_; },
                                                                [this](uintptr_t address) { movePointer(address); });
}

[[gnu::always_inline]] void ImageView::movePointer(uintptr_t address) {
    if (isFixed(address)) return;
    auto& pointer = *reinterpret_cast<uintptr_t*>(address);
    if (pointer - base_ < size_) pointer += distance_;
}

[[gnu::always_inline]] bool ImageView::isFixed(uintptr_t address) {
    auto holds = [&](const section_64& section) { return address - slide_ - section.addr < section.size; };
    if (section_ && holds(*section_)) return isFixed_;
    section_ = nullptr;
    for (uint32_t index = 0; index < segmentCount_; ++index) {
        auto* sections = reinterpret_cast<const section_64*>(segments_[index] + 1);
        for (uint32_t place = 0; place < segments_[index]->nsects; ++place) {
            if (holds(sections[place])) section_ = sections + place;
        }
    }
    isFixed_ = !section_ || isFixedSection(*section_);
    return isFixed_;
}

uintptr_t ImageView::place() {
    if (!information_ || !contents_) fail(kFailure);
    reserveImage();
    for (uint32_t index = 0; index < segmentCount_; ++index) {
        if (segments_[index]->initprot) mapSegment(*segments_[index]);
    }
    setProtection(PROT_READ | PROT_WRITE);
    movePointers();
    setProtection(PROT_READ);
    return distance_;
}

}

#pragma clang attribute pop
