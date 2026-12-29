package gg.sona.sora.lower

internal enum class TestRole(val annotation: String, val hook: String? = null) {
    TEST("kotlin.test/Test"),
    BEFORE_TEST("kotlin.test/BeforeTest"),
    AFTER_TEST("kotlin.test/AfterTest"),
    BEFORE_CLASS("kotlin.test/BeforeClass", "BEFORE_CLASS"),
    AFTER_CLASS("kotlin.test/AfterClass", "AFTER_CLASS"),
}
