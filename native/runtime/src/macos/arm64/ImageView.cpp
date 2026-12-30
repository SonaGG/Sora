#include "ImageView.h"

#include <mach/mach.h>
#include <mach/mach_vm.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>

#include "ImageAddress.h"
#include "Platform.h"
#include "PointerPositions.h"

namespace sora {

namespace {

constexpr uintptr_t kPageSize = 1 << 14;
constexpr unsigned kAttempts = 1000;
constexpr const char* kFixedSections[] = {"__objc_", "__cfstring", "__thread_vars", "__mod_init_func"};

}

ImageView::ImageView(const mach_header_64& header) : header_(header), base_(reinterpret_cast<uintptr_t>(&header)) {
    visitCommands([this](const load_command& command) {
        if (command.cmd == LC_DYLD_INFO_ONLY) information_ = reinterpret_cast<const dyld_info_command*>(&command);
        if (command.cmd != LC_SEGMENT_64) return;
        auto& segment = reinterpret_cast<const segment_command_64&>(command);
        if (segmentCount_ == sizeof(segments_) / sizeof(*segments_)) fail("the program has too many segments");
        segments_[segmentCount_++] = &segment;
        if (!strcmp(segment.segname, SEG_TEXT)) slide_ = base_ - segment.vmaddr;
        if (!strcmp(segment.segname, SEG_LINKEDIT)) contents_ = &segment;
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

uintptr_t ImageView::place() {
    if (!information_ || !contents_) fail("the program has no list of its pointers");
    reserveImage();
    for (uint32_t index = 0; index < segmentCount_; ++index) {
        if (segments_[index]->initprot) mapSegment(*segments_[index]);
    }
    setProtection(PROT_READ | PROT_WRITE);
    movePointers();
    setProtection(PROT_READ);
    return distance_;
}

void ImageView::reserveImage() {
    auto choices = static_cast<uint32_t>(((uintptr_t{1} << 32) - size_) / kPageSize);
    for (unsigned attempt = 0; attempt < kAttempts; ++attempt) {
        mach_vm_address_t address = kImageBase + arc4random_uniform(choices) * kPageSize;
        if (mach_vm_allocate(mach_task_self(), &address, size_, VM_FLAGS_FIXED) != KERN_SUCCESS) continue;
        distance_ = address - base_;
        return;
    }
    fail("no memory is free for the program");
}

void ImageView::mapSegment(const segment_command_64& segment) {
    auto source = segment.vmaddr + slide_;
    mach_vm_address_t address = source + distance_;
    vm_prot_t current;
    vm_prot_t maximum;
    auto result = mach_vm_remap(mach_task_self(), &address, segment.vmsize, 0, VM_FLAGS_FIXED | VM_FLAGS_OVERWRITE, mach_task_self(), source, false,
                                &current, &maximum, VM_INHERIT_COPY);
    if (result != KERN_SUCCESS) fail("cannot map the program");
}

void ImageView::setProtection(int protection) {
    for (uint32_t index = 0; index < segmentCount_; ++index) {
        auto& segment = *segments_[index];
        if (!(segment.flags & SG_READ_ONLY)) continue;
        if (mprotect(reinterpret_cast<void*>(segment.vmaddr + slide_), segment.vmsize, protection)) fail("cannot prepare the constants of the program");
    }
}

void ImageView::movePointers() {
    auto* positions = reinterpret_cast<const uint8_t*>(contents_->vmaddr + slide_ + information_->rebase_off - contents_->fileoff);
    PointerPositions(positions, information_->rebase_size).visit([this](uint8_t index) { return segments_[index]->vmaddr + slide_; },
                                                                [this](uintptr_t address) { movePointer(address); });
}

void ImageView::movePointer(uintptr_t address) {
    if (isFixed(address)) return;
    auto& pointer = *reinterpret_cast<uintptr_t*>(address);
    if (pointer - base_ < size_) pointer += distance_;
}

bool ImageView::isFixed(uintptr_t address) {
    auto holds = [&](const section_64& section) { return address - slide_ - section.addr < section.size; };
    if (!section_ || !holds(*section_)) {
        section_ = nullptr;
        for (uint32_t index = 0; index < segmentCount_; ++index) {
            auto& segment = *segments_[index];
            if (address - slide_ - segment.vmaddr >= segment.vmsize) continue;
            auto* sections = reinterpret_cast<const section_64*>(&segment + 1);
            for (uint32_t place = 0; place < segment.nsects; ++place) {
                if (holds(sections[place])) section_ = sections + place;
            }
        }
        if (!section_) return true;
    }
    for (auto* name : kFixedSections) {
        if (!strncmp(section_->sectname, name, strlen(name))) return true;
    }
    return false;
}

}
