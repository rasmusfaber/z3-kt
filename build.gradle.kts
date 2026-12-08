plugins {
    kotlin("jvm") version "2.5.0"
    id("org.jetbrains.dokka") version "2.3.0"   // fills the javadoc jar with the KDoc pages
    id("com.vanniktech.maven.publish") version "0.37.0"
}

// The Maven Central namespace. Group and project name are also what lets a composite build (includeBuild) put a
// clone of this repository in the place of the published xyz.faber:z3-kt.
group = "xyz.faber"
// The version is not set here: gradle.properties has a placeholder, and a release passes the real one as the Gradle
// property "version" (RELEASING.md). An assignment in this file would win over that; the check below refuses it.

// Signing is switched on at release time by the Gradle property signAllPublications=true (see RELEASING.md),
// so that every other build, publishToMavenLocal included, works without a key.
mavenPublishing {
    publishToMavenCentral()
    pom {
        name = "z3-kt"
        description = "A typed Kotlin API for the Z3 SMT solver"
        url = "https://github.com/rasmusfaber/z3-kt"
        licenses {
            license {
                name = "MIT"
                url = "https://opensource.org/license/mit"
            }
        }
        developers {
            developer {
                id = "rasmusfaber"
                name = "Rasmus Faber-Espensen"
                url = "https://github.com/rasmusfaber"
            }
        }
        scm {
            url = "https://github.com/rasmusfaber/z3-kt"
            connection = "scm:git:https://github.com/rasmusfaber/z3-kt.git"
            developerConnection = "scm:git:ssh://git@github.com/rasmusfaber/z3-kt.git"
        }
    }
}

// Nothing is uploaded under a version that is not a release version, or that is not the one asked for. Without this,
// a forgotten -Pversion=<VERSION> would send the placeholder to Central's snapshot repository, unsigned (the plugin
// asks for no signature on a -SNAPSHOT), and a version assigned in this file would be uploaded in the place of the
// one asked for. publishToMavenLocal is another task type and takes any version.
tasks.withType<PublishToMavenRepository>().configureEach {
    val version = provider { publication.version }   // a provider: the task has no publication yet when this runs
    val asked = providers.gradleProperty("version")
    doFirst {
        check(Regex("""\d+\.\d+\.\d+""").matches(version.get())) {
            "'${version.get()}' is not a release version: pass -Pversion=<VERSION>"
        }
        check(version.get() == asked.orNull) {
            "the upload would have version '${version.get()}', but the Gradle property version is '${asked.orNull}'"
        }
    }
}

repositories {
    mavenCentral()
}

dependencies {
    api("tools.aqua:z3-turnkey:5.3.3")

    testImplementation(kotlin("test"))
    testImplementation(kotlin("compiler-embeddable"))   // MustNotCompileTest compiles its case files in-process
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    jvmToolchain(25)
    compilerOptions.jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17   // class files a JDK 17 consumer can load
}
tasks.withType<JavaCompile>().configureEach { options.release = 17 }   // no Java sources: this sets the published org.gradle.jvm.version

// The tests are compiled the way the README recommends to consumers: a dropped library result is an error.
tasks.compileTestKotlin {
    compilerOptions.freeCompilerArgs.addAll(
        "-Xreturn-value-checker=full",
        "-Xwarning-level=RETURN_VALUE_NOT_USED:error",
        "-Xwarning-level=RETURN_VALUE_NOT_USED_COERCION:error",
    )
}

// The library promises JDK 17, and the build itself needs JDK 25. -PtestJdk=17 runs the tests on a JDK of that version,
// which Gradle finds or downloads as it does the toolchain above; compilation stays as it is.
val testJdk = providers.gradleProperty("testJdk").map { it.toInt() }.getOrElse(25)

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(testJdk) }
    // Z3 loads a native library; the embedded Kotlin compiler still calls sun.misc.Unsafe. Both warn on JDK 25 otherwise.
    // The second option exists from JDK 23 on, and an older JVM does not start with it.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    if (testJdk >= 23) jvmArgs("--sun-misc-unsafe-memory-access=allow")

    // z3-turnkey unpacks 41 MB of native libraries into java.io.tmpdir on every JVM start, and /tmp is memory-backed
    // on some systems. So each test task gets a directory under build/ instead.
    val nativeTmp = layout.buildDirectory.dir("tmp/$name-jvm")
    doFirst { nativeTmp.get().asFile.mkdirs() }
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Djava.io.tmpdir=${nativeTmp.get().asFile}") })

    // MustNotCompileTest reads the case files as plain files and compiles each against the library's own classpath.
    val cases = layout.projectDirectory.dir("src/negative/kotlin")
    val caseClasspath = sourceSets.main.get().runtimeClasspath
    inputs.dir(cases).withPropertyName("negativeCases").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(caseClasspath).withPropertyName("caseClasspath").withNormalizer(ClasspathNormalizer::class)
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-Dz3kt.cases=${cases.asFile}", "-Dz3kt.caseClasspath=${caseClasspath.asPath}")
    })

    // TestShapeTest checks that no @Test function returns a value: JUnit skips such a function without a word.
    val testClassDirs = sourceSets.test.get().output.classesDirs
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dz3kt.testClasses=${testClassDirs.asPath}") })
}

tasks.test {
    useJUnitPlatform { excludeTags("slow") }
}

tasks.register<Test>("slowTest") {
    description = "Runs the tests tagged \"slow\"."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("slow") }
}
