package xyz.faber.z3

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * One test per file under src/negative/kotlin. The first line of a case says what the compiler must do with it:
 *
 *     // EXPECT-ERROR: fragment      compilation fails and an error contains the fragment
 *     // EXPECT-WARNING: fragment    compilation succeeds and a warning contains the fragment
 *     // EXPECT-OK                   compilation succeeds without a warning
 *
 * Each case's diagnostics are printed, so the test report shows the compiler's exact wording.
 */
class MustNotCompileTest {
    @TestFactory
    fun cases(): List<DynamicTest> {
        val directory = File(System.getProperty("z3kt.cases") ?: error("z3kt.cases is not set: run the tests through Gradle"))
        val files = directory.walkTopDown().filter { it.isFile && it.extension == "kt" }.sorted().toList()
        assertTrue(files.isNotEmpty(), "no case files in $directory")
        return files.map { file -> dynamicTest(file.relativeTo(directory).path.removeSuffix(".kt")) { verify(file) } }
    }

    /** The positive half of the contract, compiled as a consumer would: no internal declaration is in reach. */
    @TestFactory
    fun positives(): List<DynamicTest> = listOf("ApiSurface.kt", "examples/Programs.kt").map { name ->
        dynamicTest(name) {
            val result = compileAlone(File("src/test/kotlin/xyz/faber/z3/$name"))
            println("$name: $result")
            assertTrue(result.succeeded && result.warnings.isEmpty(), "must compile against the public API alone without a warning, but does not:\n$result")
        }
    }

    private fun verify(file: File) {
        val header = file.useLines { it.first() }
        val result = compileAlone(file)
        println("${file.name}: $result")
        fun fragmentOf(prefix: String) = header.removePrefix(prefix).trim().also { assertTrue(it.isNotEmpty(), "$prefix needs a fragment") }
        when {
            header.startsWith("// EXPECT-ERROR:") -> {
                val fragment = fragmentOf("// EXPECT-ERROR:")
                assertTrue(!result.succeeded, "must not compile, but does:\n$result")
                assertTrue(result.errors.any { fragment in it }, "no error contains \"$fragment\":\n$result")
            }
            header.startsWith("// EXPECT-WARNING:") -> {
                val fragment = fragmentOf("// EXPECT-WARNING:")
                assertTrue(result.succeeded, "must compile, but does not:\n$result")
                assertTrue(result.warnings.any { fragment in it }, "no warning contains \"$fragment\":\n$result")
            }
            header == "// EXPECT-OK" -> assertTrue(result.succeeded && result.warnings.isEmpty(), "must compile without a warning, but does not:\n$result")
            else -> fail("${file.name}: the first line must be // EXPECT-ERROR: <fragment>, // EXPECT-WARNING: <fragment> or // EXPECT-OK")
        }
    }
}
