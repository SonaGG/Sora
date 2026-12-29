#include "ForeignReferences.h"
#include "KotlinCalls.h"
#include "Message.h"
#include "Outside.h"
#include "Receiver.h"
#include "Selectors.h"
#include "Utf8.h"

extern "C" {

bool sora_objc_is_kind(sora::Object* object, void* cls);
sora::String* Kotlin_String_plusImpl(sora::String* left, sora::String* right);
[[noreturn]] void Kotlin_terminateWithUnhandledException(sora::Object* exception);

[[noreturn]] void Kotlin_ObjCExport_trapOnUndeclaredException(sora::Object* exception) {
    sora::RootScope scope(&exception, 1);
    Kotlin_processUnhandledException(exception);
    Kotlin_terminateWithUnhandledException(exception);
}

sora::Object* Kotlin_ObjCExport_ExceptionDetails(sora::Object*, sora::Object* exception) {
    if (!sora_objc_is_kind(exception, sora::foundation.exception)) return nullptr;
    sora::Receiver receiver(exception);
    id name;
    id reason;
    sora::outside([&, foreign = receiver.get()] {
        name = objc_retain(sora::send(foreign, sora::selectors.name));
        reason = objc_retain(sora::send(foreign, sora::selectors.reason));
    });
    sora::Object* parts[] = {nullptr, nullptr};
    sora::RootScope scope(parts, 2);
    parts[0] = name ? sora::takeForeign(name) : sora::decodeText("(null)");
    parts[1] = sora::decodeText(":: ");
    parts[0] = Kotlin_String_plusImpl(static_cast<sora::String*>(parts[0]), static_cast<sora::String*>(parts[1]));
    parts[1] = reason ? sora::takeForeign(reason) : sora::decodeText("(null)");
    return Kotlin_String_plusImpl(static_cast<sora::String*>(parts[0]), static_cast<sora::String*>(parts[1]));
}

}
