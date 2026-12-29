#include "llvm/Support/Compression.h"

#include "Inflater.h"
#include "llvm/ADT/SmallVector.h"
#include "llvm/Support/Error.h"
#include "llvm/Support/ErrorHandling.h"

namespace llvm::compression {

namespace {

constexpr char kUnsupported[] = "Sora can not read or write zstd data";

Error failure(const char* message) { return createStringError(inconvertibleErrorCode(), message); }

template <typename Decompress>
Error fill(SmallVectorImpl<uint8_t>& output, size_t size, Decompress decompress) {
    output.resize_for_overwrite(size);
    auto error = decompress(output.data(), size);
    if (size < output.size()) output.truncate(size);
    return error;
}

}

namespace zlib {

bool isAvailable() { return true; }

void compress(ArrayRef<uint8_t>, SmallVectorImpl<uint8_t>&, int) { report_fatal_error("Sora does not compress data"); }

Error decompress(ArrayRef<uint8_t> input, uint8_t* output, size_t& size) {
    sora::Inflater inflater(input, {output, size});
    if (!inflater.run()) return failure("damaged zlib data");
    size = inflater.size();
    return Error::success();
}

Error decompress(ArrayRef<uint8_t> input, SmallVectorImpl<uint8_t>& output, size_t size) {
    return fill(output, size, [&](uint8_t* data, size_t& written) { return decompress(input, data, written); });
}

}

namespace zstd {

bool isAvailable() { return false; }

void compress(ArrayRef<uint8_t>, SmallVectorImpl<uint8_t>&, int, bool) { report_fatal_error(kUnsupported); }

Error decompress(ArrayRef<uint8_t>, uint8_t*, size_t&) { return failure(kUnsupported); }

Error decompress(ArrayRef<uint8_t>, SmallVectorImpl<uint8_t>&, size_t) { return failure(kUnsupported); }

}

const char* getReasonIfUnsupported(Format format) { return format == Format::Zlib ? nullptr : kUnsupported; }

void compress(Params, ArrayRef<uint8_t>, SmallVectorImpl<uint8_t>&) { report_fatal_error("Sora does not compress data"); }

Error decompress(DebugCompressionType type, ArrayRef<uint8_t> input, uint8_t* output, size_t size) {
    return type == DebugCompressionType::Zlib ? zlib::decompress(input, output, size) : failure(kUnsupported);
}

Error decompress(Format format, ArrayRef<uint8_t> input, SmallVectorImpl<uint8_t>& output, size_t size) {
    return format == Format::Zlib ? zlib::decompress(input, output, size) : failure(kUnsupported);
}

Error decompress(DebugCompressionType type, ArrayRef<uint8_t> input, SmallVectorImpl<uint8_t>& output, size_t size) {
    return decompress(formatFor(type), input, output, size);
}

}
