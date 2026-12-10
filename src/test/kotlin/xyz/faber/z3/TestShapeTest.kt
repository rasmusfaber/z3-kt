package xyz.faber.z3

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TestShapeTest {
    // JUnit does not run a `@Test` function that returns a value, and says nothing. `@Test fun x() = z3 { ... }` returns
    // whatever its block ends in, so it is easy to write a test that never runs. Give every test a block body or `: Unit`.
    @Test
    fun `no test function returns a value`() {
        val roots = System.getProperty("z3kt.testClasses")?.split(File.pathSeparator)?.map(::File)?.filter(File::isDirectory)
            ?: error("z3kt.testClasses is not set: run this test through Gradle")
        val offenders = roots.flatMap { root ->
            root.walkTopDown().filter { it.extension == "class" }.flatMap { file ->
                val name = file.relativeTo(root).path.removeSuffix(".class").replace(File.separatorChar, '.')
                Class.forName(name, false, javaClass.classLoader).declaredMethods.asSequence()
                    .filter { it.isAnnotationPresent(org.junit.jupiter.api.Test::class.java) && it.returnType != Void.TYPE }
                    .map { "$name.${it.name}: ${it.returnType.simpleName}" }
            }.toList()
        }
        assertTrue(roots.isNotEmpty(), "no test class directories found")
        assertEquals(emptyList(), offenders, "these @Test functions return a value and are silently skipped by JUnit")
    }

    // The compile cases show the warning for a dropped constraint on terms of Arith.kt. It comes from this annotation,
    // one per file, and a new or split file without it would let `a eq b` on a line of its own pass without a word.
    @Test
    fun `every source file switches the return-value check on`() {
        val sources = File("src/main/kotlin/xyz/faber/z3").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(sources.isNotEmpty(), "no source files found: run this test through Gradle")
        assertEquals(emptyList(), sources.filter { "@file:MustUseReturnValues" !in it.readText() }.map { it.name })
    }
}
