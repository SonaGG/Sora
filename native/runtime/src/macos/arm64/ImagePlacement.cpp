#include "ImagePlacement.h"

#include <mach-o/getsect.h>

#include "ImageView.h"

extern "C" {

struct unw_dynamic_unwind_sections {
    uintptr_t dso_base;
    uintptr_t dwarf_section;
    size_t dwarf_section_length;
    uintptr_t compact_unwind_section;
    size_t compact_unwind_section_length;
};

using FindUnwindSections = int (*)(uintptr_t address, unw_dynamic_unwind_sections* sections);

__attribute__((weak_import)) int __unw_add_find_dynamic_unwind_sections(FindUnwindSections find);

extern const mach_header_64 __dso_handle;

}

namespace sora {

namespace {

uintptr_t distance;

int findUnwindSections(uintptr_t address, unw_dynamic_unwind_sections* sections) {
    auto* header = reinterpret_cast<const mach_header_64*>(reinterpret_cast<uintptr_t>(&__dso_handle) + distance);
    unsigned long size = 0;
    auto* text = getsegmentdata(header, SEG_TEXT, &size);
    if (address - reinterpret_cast<uintptr_t>(text) >= size) return 0;
    sections->dso_base = reinterpret_cast<uintptr_t>(header);
    sections->dwarf_section = reinterpret_cast<uintptr_t>(getsectiondata(header, SEG_TEXT, "__eh_frame", &size));
    sections->dwarf_section_length = sections->dwarf_section ? size : 0;
    sections->compact_unwind_section = reinterpret_cast<uintptr_t>(getsectiondata(header, SEG_TEXT, "__unwind_info", &size));
    sections->compact_unwind_section_length = sections->compact_unwind_section ? size : 0;
    return 1;
}

}

uintptr_t placeImage() {
    distance = ImageView(__dso_handle).place();
    if (__unw_add_find_dynamic_unwind_sections) __unw_add_find_dynamic_unwind_sections(findUnwindSections);
    return distance;
}

}
