#include "Selectors.h"

namespace sora {

void Selectors::load() {
    addObject = sel_registerName("addObject:");
    allKeysForObject = sel_registerName("allKeysForObject:");
    allocWithZone = sel_registerName("allocWithZone:");
    charValue = sel_registerName("charValue");
    conformsToProtocol = sel_registerName("conformsToProtocol:");
    containsObject = sel_registerName("containsObject:");
    count = sel_registerName("count");
    description = sel_registerName("description");
    doubleValue = sel_registerName("doubleValue");
    floatValue = sel_registerName("floatValue");
    getCharacters = sel_registerName("getCharacters:range:");
    hash = sel_registerName("hash");
    initWithBool = sel_registerName("initWithBool:");
    initWithBytes = sel_registerName("initWithBytes:length:encoding:");
    initWithChar = sel_registerName("initWithChar:");
    initWithCharacters = sel_registerName("initWithCharacters:length:");
    initWithDouble = sel_registerName("initWithDouble:");
    initWithFloat = sel_registerName("initWithFloat:");
    initWithInt = sel_registerName("initWithInt:");
    initWithLongLong = sel_registerName("initWithLongLong:");
    initWithShort = sel_registerName("initWithShort:");
    initWithUnsignedChar = sel_registerName("initWithUnsignedChar:");
    initWithUnsignedInt = sel_registerName("initWithUnsignedInt:");
    initWithUnsignedLongLong = sel_registerName("initWithUnsignedLongLong:");
    initWithUnsignedShort = sel_registerName("initWithUnsignedShort:");
    insertObject = sel_registerName("insertObject:atIndex:");
    isEqual = sel_registerName("isEqual:");
    isKindOfClass = sel_registerName("isKindOfClass:");
    keyEnumerator = sel_registerName("keyEnumerator");
    length = sel_registerName("length");
    longLongValue = sel_registerName("longLongValue");
    member = sel_registerName("member:");
    name = sel_registerName("name");
    nextObject = sel_registerName("nextObject");
    objCType = sel_registerName("objCType");
    objectAtIndex = sel_registerName("objectAtIndex:");
    objectEnumerator = sel_registerName("objectEnumerator");
    objectForKey = sel_registerName("objectForKey:");
    reason = sel_registerName("reason");
    removeObjectAtIndex = sel_registerName("removeObjectAtIndex:");
    replaceObject = sel_registerName("replaceObjectAtIndex:withObject:");
    unsignedLongLongValue = sel_registerName("unsignedLongLongValue");
}

}
