#include "KotlinCalls.h"

extern "C" {

[[noreturn]] void Kotlin_terminateWithUnhandledException(sora::Object* exception) {
    sora_report_uncaught(sora_describe_exception(exception));
}

void Kotlin_processUnhandledException(sora::Object* exception) {
    if (auto* unhandled = sora_run_unhandled_hook(exception)) Kotlin_terminateWithUnhandledException(unhandled);
}

}
