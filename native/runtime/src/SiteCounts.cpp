#include "Heap.h"
#include "OutputBuffer.h"

namespace {

constexpr uint32_t kWords = 2;

void append(sora::OutputBuffer& output, int64_t value) {
    char digits[20];
    size_t size = 0;
    do digits[size++] = static_cast<char>('0' + value % 10);
    while (value /= 10);
    while (size) output.append(static_cast<uint32_t>(digits[--size]));
}

void append(sora::OutputBuffer& output, const char* name, int64_t first, int64_t second) {
    output.append(name);
    output.append(uint32_t{'\t'});
    append(output, first);
    output.append(uint32_t{'\t'});
    append(output, second);
    output.append(uint32_t{'\n'});
}

}

extern "C" {

int64_t sora_allocated_bytes(sora::Object*);

void sora_report_sites(const int64_t* counts, int32_t sites) {
    sora::OutputBuffer output(sora::writeError);
    append(output, "allocated", sites, sora_allocated_bytes(nullptr));
    for (int32_t site = 0; site < sites; ++site) {
        const auto* count = counts + static_cast<size_t>(site) * kWords;
        if (count[0]) {
            output.append("count\t");
            append(output, site);
            append(output, "", count[0], count[1]);
        }
    }
}

}
