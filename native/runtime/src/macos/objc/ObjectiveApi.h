#pragma once

#include <cstddef>
#include <cstdint>

struct objc_object;
struct objc_class;
struct objc_selector;
struct objc_ivar;
struct objc_protocol;
struct dispatch_queue_s;

using id = objc_object*;
using Class = objc_class*;
using SEL = objc_selector*;
using IMP = void (*)();

#ifdef __aarch64__
using BOOL = bool;
#define SORA_BOOL_ENCODING "B"
#else
using BOOL = signed char;
#define SORA_BOOL_ENCODING "c"
#endif

struct objc_super {
    id receiver;
    Class superclass;
};

extern "C" {

void objc_msgSend();
void objc_msgSendSuper();

Class objc_getClass(const char* name);
objc_protocol* objc_getProtocol(const char* name);
Class objc_allocateClassPair(Class superclass, const char* name, size_t extraBytes);
void objc_registerClassPair(Class cls);
Class object_getClass(id object);
Class class_getSuperclass(Class cls);
id class_createInstance(Class cls, size_t extraBytes);
bool class_addIvar(Class cls, const char* name, size_t size, uint8_t alignment, const char* encoding);
objc_ivar* class_getInstanceVariable(Class cls, const char* name);
ptrdiff_t ivar_getOffset(objc_ivar* variable);
bool class_addMethod(Class cls, SEL selector, IMP implementation, const char* encoding);
bool class_addProtocol(Class cls, objc_protocol* protocol);
SEL sel_registerName(const char* name);

id objc_alloc(Class cls);
id objc_allocWithZone(Class cls);
id objc_retain(id object);
void objc_release(id object);
id objc_autorelease(id object);
id objc_autoreleaseReturnValue(id object);
id objc_retainAutoreleaseReturnValue(id object);
void* objc_autoreleasePoolPush();
void objc_autoreleasePoolPop(void* pool);
id objc_initWeak(id* cell, id object);
id objc_loadWeakRetained(id* cell);
void objc_destroyWeak(id* cell);

extern void* _NSConcreteMallocBlock[];
void* _Block_copy(const void* block);

extern dispatch_queue_s _dispatch_main_q;
dispatch_queue_s* dispatch_get_global_queue(intptr_t identifier, uintptr_t flags);
void dispatch_async_f(dispatch_queue_s* queue, void* context, void (*routine)(void* context));

int pthread_main_np();

}
