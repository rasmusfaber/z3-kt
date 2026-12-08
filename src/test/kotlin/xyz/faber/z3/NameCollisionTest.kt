package xyz.faber.z3

import com.microsoft.z3.Context
import java.io.File
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** `com.microsoft.z3.*` and `xyz.faber.z3.*` can both be star-imported: no class of the library reuses a simple name of Z3's. */
class NameCollisionTest {
    @Test
    fun noLibraryClassReusesAZ3ClassName() {
        val z3Jar = File(Context::class.java.protectionDomain.codeSource.location.toURI())
        val z3Names = ZipFile(z3Jar).use { jar ->
            jar.entries().asSequence().map { it.name }
                .filter { it.startsWith("com/microsoft/z3/") && it.endsWith(".class") && '$' !in it }
                .map { it.substringAfterLast('/').removeSuffix(".class") }.toSet()
        }
        val libraryClasses = File(Z3::class.java.protectionDomain.codeSource.location.toURI())
        val libraryNames = File(libraryClasses, "xyz/faber/z3").listFiles().orEmpty()
            .map { it.name }.filter { it.endsWith(".class") && '$' !in it }.map { it.removeSuffix(".class") }.toSet()
        assertTrue("Solver" in z3Names && "Z3Solver" in libraryNames, "the two listings are not what this test thinks they are")
        assertEquals(emptySet(), libraryNames intersect z3Names)
    }
}
