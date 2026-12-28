#pragma once

#include "ReferenceTable.h"
#include "String.h"

extern "C" {

[[gnu::weak]] sora::Object* sora_run_job(void* job, sora::ReferenceSlot* argument, sora::ReferenceSlot** result);
[[gnu::weak]] sora::Object* sora_run_operation(sora::ReferenceSlot* operation);
[[gnu::weak]] sora::Object* sora_run_cleaner(sora::ReferenceSlot* action);
[[gnu::weak]] sora::Object* sora_run_unhandled_hook(sora::Object* exception);
[[gnu::weak]] sora::Object* sora_report_unhandled(sora::Object* exception);
[[gnu::weak]] sora::String* sora_describe_exception(sora::Object* exception);
[[noreturn, gnu::weak, gnu::cold]] void sora_throw_worker_terminated();
[[noreturn, gnu::weak, gnu::cold]] void sora_throw_wrong_worker();
[[noreturn, gnu::weak, gnu::cold]] void sora_throw_invalid_future();

[[noreturn]] void sora_report_uncaught(sora::String* text);
void Kotlin_processUnhandledException(sora::Object* exception);

}
