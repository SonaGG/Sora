package suites

import kotlin.test.AfterClass
import kotlin.test.AfterTest
import kotlin.test.BeforeClass
import kotlin.test.BeforeTest
import kotlin.test.Ignore
import kotlin.test.Test

@BeforeClass
fun start() = println("> start")

@BeforeTest
fun setUp() = println("> set up")

@Test
fun loose() = println("> loose")

@Test
@Ignore
fun looseIgnored() = println("> loose ignored ran")

@AfterTest
fun tearDown() = println("> tear down")

@AfterClass
fun finish() = println("> finish")
