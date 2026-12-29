#include "NameCache.h"

namespace sora {

namespace {

NameCache relativeNames;

String* nameOf(TypeInfo* type) { return inImage<String>(type->name); }

String* slice(String* name, size_t start, size_t end) {
    return String::slice(name, sizeof(String) + (start << name->isWide), end - start, name->isWide);
}

}

}

extern "C" {

sora::String* Kotlin_TypeInfo_getPackageName(sora::TypeInfo* type, bool checksFlags) {
    if (checksFlags && !(type->nameFlags & sora::TypeInfo::kShowsPackage)) return nullptr;
    return sora::slice(sora::nameOf(type), 0, type->nameFlags & sora::TypeInfo::kPackageLength);
}

sora::String* Kotlin_TypeInfo_getRelativeName(sora::TypeInfo* type, bool checksFlags) {
    if (checksFlags && !(type->nameFlags & sora::TypeInfo::kShowsName)) return nullptr;
    return sora::relativeNames.find(type, [type] {
        auto* name = sora::nameOf(type);
        size_t packageLength = type->nameFlags & sora::TypeInfo::kPackageLength;
        return sora::slice(name, packageLength ? packageLength + 1 : 0, name->length());
    });
}

}
