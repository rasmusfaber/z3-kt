package xyz.faber.z3

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.arguments.K2JVMCompilerArguments
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSourceLocation
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.jetbrains.kotlin.config.Services
import java.io.File
import java.nio.file.Files

/** What the compiler said about one file. Each diagnostic is "line:column message". */
class Compilation(val succeeded: Boolean, val errors: List<String>, val warnings: List<String>) {
    override fun toString(): String =
        (listOf(if (succeeded) "COMPILES" else "REJECTED") + errors.map { "e: $it" } + warnings.map { "w: $it" }).joinToString("\n")
}

/**
 * Compiles one Kotlin file on its own, as a consumer of the library would: in this JVM, with the compiler's default
 * settings, against the library's compiled classes. No Gradle task and no incremental state is involved, so the
 * answer depends on the file and the classpath only. The build passes the classpath in `z3kt.caseClasspath`.
 */
fun compileAlone(source: File): Compilation {
    val libraryClasspath = System.getProperty("z3kt.caseClasspath") ?: error("z3kt.caseClasspath is not set: run the tests through Gradle")
    val errors = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    val collector = object : MessageCollector {
        override fun clear() {}
        override fun hasErrors(): Boolean = errors.isNotEmpty()
        override fun report(severity: CompilerMessageSeverity, message: String, location: CompilerMessageSourceLocation?) {
            val line = "${location?.line ?: 0}:${location?.column ?: 0} $message"
            if (severity.isError) errors += line else if (severity.isWarning) warnings += line
        }
    }
    val output = Files.createTempDirectory("must-not-compile").toFile()   // never read back: nothing leaks between files
    val arguments = K2JVMCompilerArguments().apply {
        freeArgs = listOf(source.path)
        classpath = libraryClasspath.split(File.pathSeparator).filter { File(it).exists() }.joinToString(File.pathSeparator)
        destination = output.path
        jvmTarget = Runtime.version().feature().toString()   // not below 17, the target the library's inline functions carry
        noStdlib = true   // the stdlib is on the classpath above; without this the compiler looks for a Kotlin home
        noReflect = true
    }
    try {
        val exitCode = K2JVMCompiler().exec(collector, Services.EMPTY, arguments)
        return Compilation(exitCode == ExitCode.OK, errors, warnings)
    } finally {
        output.deleteRecursively()
    }
}
