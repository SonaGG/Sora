#pragma once

#include "ObjectiveApi.h"

namespace sora {

struct Selectors {
    SEL addObject;
    SEL allKeysForObject;
    SEL allocWithZone;
    SEL charValue;
    SEL conformsToProtocol;
    SEL containsObject;
    SEL count;
    SEL description;
    SEL doubleValue;
    SEL floatValue;
    SEL getCharacters;
    SEL hash;
    SEL initWithBool;
    SEL initWithBytes;
    SEL initWithChar;
    SEL initWithCharacters;
    SEL initWithDouble;
    SEL initWithFloat;
    SEL initWithInt;
    SEL initWithLongLong;
    SEL initWithShort;
    SEL initWithUnsignedChar;
    SEL initWithUnsignedInt;
    SEL initWithUnsignedLongLong;
    SEL initWithUnsignedShort;
    SEL insertObject;
    SEL isEqual;
    SEL isKindOfClass;
    SEL keyEnumerator;
    SEL length;
    SEL longLongValue;
    SEL member;
    SEL name;
    SEL nextObject;
    SEL objCType;
    SEL objectAtIndex;
    SEL objectEnumerator;
    SEL objectForKey;
    SEL reason;
    SEL removeObjectAtIndex;
    SEL replaceObject;
    SEL unsignedLongLongValue;

    void load();
};

extern Selectors selectors;

}
