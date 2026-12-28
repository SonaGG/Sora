#include "../src/CommandLine.h"
#include "TestSupport.h"

namespace sora::test {

namespace {

void checkArguments(const char16_t* text, std::initializer_list<const char16_t*> expected) {
    CommandLine line(text);
    line.skipProgram();
    for (auto* argument : expected) {
        EXPECT(line.hasNext());
        bool isSame = true;
        line.next([&](char16_t unit) {
            isSame = isSame && *argument == unit;
            if (*argument) ++argument;
        });
        EXPECT(isSame && !*argument);
    }
    EXPECT(!line.hasNext());
}

}

void testCommandLine() {
    checkArguments(u"", {});
    checkArguments(u"program.exe", {});
    checkArguments(u"\"C:\\some folder\\program.exe\"  ", {});
    checkArguments(u"\"C:\\some folder\\program.exe\" one\ttwo  three ", {u"one", u"two", u"three"});
    checkArguments(u"p \"a b\" c\" d\"e", {u"a b", u"c de"});
    checkArguments(u"p \"\" x", {u"", u"x"});
    checkArguments(u"p a\\\\b d\"e f\"g h", {u"a\\\\b", u"de fg", u"h"});
    checkArguments(u"p a\\\\\\\"b c d", {u"a\\\"b", u"c", u"d"});
    checkArguments(u"p a\\\\\\\\\"b c\" d e", {u"a\\\\b c", u"d", u"e"});
    checkArguments(u"p \"a\"\"b\" c", {u"a\"b", u"c"});
    checkArguments(u"p folder\\ next", {u"folder\\", u"next"});
    checkArguments(u"p \u00E9 \u4E2D\u6587", {u"\u00E9", u"\u4E2D\u6587"});
}

}
