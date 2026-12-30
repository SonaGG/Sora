#pragma once

#include <mach-o/loader.h>

#include <cstdint>

extern "C" {

struct dyld_unwind_sections {
    const mach_header* mh;
    const void* dwarf_section;
    uintptr_t dwarf_section_length;
    const void* compact_unwind_section;
    uintptr_t compact_unwind_section_length;
};

bool _dyld_find_unwind_sections(void* address, dyld_unwind_sections* sections);

}
