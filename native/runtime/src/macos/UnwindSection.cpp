#include "UnwindSection.h"

#include <mach-o/dyld.h>
#include <mach-o/getsect.h>
#include <mach-o/loader.h>

#include "CompactTable.h"
#include "Platform.h"

extern "C" {

struct dyld_unwind_sections {
    const mach_header* mh;
    const void* dwarf_section;
    uintptr_t dwarf_section_length;
    const void* compact_unwind_section;
    uintptr_t compact_unwind_section_length;
};

bool _dyld_find_unwind_sections(void* address, dyld_unwind_sections* sections);

extern const mach_header_64 _mh_execute_header;

}

namespace sora {

namespace {

constexpr uint32_t kModeMask = 0x0F000000;
constexpr uint32_t kOffsetMask = 0x00FFFFFF;
#ifdef __aarch64__
constexpr uint32_t kDescribed = 0x03000000;
#else
constexpr uint32_t kDescribed = 0x04000000;
#endif

template <typename T>
const T* at(const uint8_t* base, uint32_t offset) {
    return reinterpret_cast<const T*>(base + offset);
}

template <typename T, typename Function>
const T* last(const T* entries, uint32_t count, uint32_t offset, Function functionOf) {
    if (!count || functionOf(*entries) > offset) return nullptr;
    while (count > 1) {
        auto half = count / 2;
        entries += functionOf(entries[half]) <= offset ? half : 0;
        count -= half;
    }
    return entries;
}

CompactTable::Entry entryOf(const uint8_t* index, uint32_t offset) {
    auto& header = *at<CompactTable::Header>(index, 0);
    auto* page = last(at<CompactTable::Page>(index, header.pages), header.pageCount, offset, [](auto& page) { return page.function; });
    if (!page || !page->entries) return {};
    auto* start = index + page->entries;
    auto& contents = *at<CompactTable::PageHeader>(start, 0);
    if (contents.kind == CompactTable::kRegularPage) {
        auto* entry = last(at<CompactTable::Entry>(start, contents.entries), contents.entryCount, offset, [](auto& entry) { return entry.function; });
        return entry ? *entry : CompactTable::Entry{};
    }
    auto* entry = last(at<uint32_t>(start, contents.entries), contents.entryCount, offset - page->function,
                       [](uint32_t entry) { return entry & kOffsetMask; });
    if (!entry) return {};
    auto code = *entry >> 24;
    auto encoding = code < header.encodingCount ? at<uint32_t>(index, header.encodings)[code]
                                                : at<uint32_t>(start, contents.encodings)[code - header.encodingCount];
    return {page->function + (*entry & kOffsetMask), encoding};
}

UnwindSection sectionOf(const mach_header_64* header, const void* index, const void* descriptions) {
    auto begin = reinterpret_cast<uintptr_t>(header);
    unsigned long size = 0;
    getsegmentdata(header, "__TEXT", &size);
    return {begin, begin + size, static_cast<const uint8_t*>(index), static_cast<const uint8_t*>(descriptions)};
}

UnwindSection findProgram() {
    unsigned long size;
    auto* index = getsectiondata(&_mh_execute_header, "__TEXT", "__unwind_info", &size);
    return sectionOf(&_mh_execute_header, index, getsectiondata(&_mh_execute_header, "__TEXT", "__eh_frame", &size));
}

}

UnwindEntry UnwindSection::find(uintptr_t address) const {
    if (!index) return {};
    auto entry = entryOf(index, static_cast<uint32_t>(address - begin));
    if ((entry.encoding & kModeMask) == kDescribed) return {descriptions + (entry.encoding & kOffsetMask), 0, 0};
    return {nullptr, begin + entry.function, entry.encoding};
}

UnwindSection UnwindSection::ofProgram() {
    static const UnwindSection program = findProgram();
    return program;
}

UnwindSection UnwindSection::ofLibrary(uintptr_t address) {
    dyld_unwind_sections found;
    if (!_dyld_find_unwind_sections(reinterpret_cast<void*>(address), &found)) fail("a frame is outside every library");
    return sectionOf(reinterpret_cast<const mach_header_64*>(found.mh), found.compact_unwind_section, found.dwarf_section);
}

}
