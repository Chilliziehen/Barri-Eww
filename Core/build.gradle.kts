import java.io.File
import java.nio.file.Path
import java.util.Locale
import org.gradle.api.provider.Provider

// Barri-Eww Core build (spec §3.1: Gradle, Java SE 25; §4.1: JUnit 5; §4.5: JaCoCo).
plugins {
    `java-library`
    jacoco
}

group = "barrieww"
version = "0.1.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform {
        excludeTags("nativeIntegration")
    }
    // Repository-level shared fixtures (cross-language golden files, ADR-0002).
    systemProperty(
        "barrieww.testDataDirectory",
        layout.projectDirectory.dir("../TestData").asFile.absolutePath)
}

val nativeLibraryFileProvider: Provider<File> = providers.provider {
    val nativeLibraryPathProperty = providers.gradleProperty(
        "barriewwNativeLibraryPath").orNull
        ?: throw GradleException(
            "nativeIntegrationTest requires -PbarriewwNativeLibraryPath=<absolute-library-file>")
    val nativeLibraryPath = Path.of(nativeLibraryPathProperty)
    if (!nativeLibraryPath.isAbsolute) {
        throw GradleException(
            "barriewwNativeLibraryPath must be absolute: $nativeLibraryPathProperty")
    }
    val nativeLibraryFile = nativeLibraryPath.normalize().toFile()
    if (!nativeLibraryFile.isFile) {
        throw GradleException(
            "barriewwNativeLibraryPath must name an existing file: $nativeLibraryFile")
    }
    nativeLibraryFile
}

val nativeIntegrationTest = tasks.register<Test>("nativeIntegrationTest") {
    description = "Runs the real Java-to-Native FFM integration tests."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("nativeIntegration")
    }
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty(
        "barrieww.testDataDirectory",
        layout.projectDirectory.dir("../TestData").asFile.absolutePath)
    shouldRunAfter(tasks.test)
    inputs.property(
        "nativeFfmSharedLibraryPath",
        providers.gradleProperty("barriewwNativeLibraryPath"))
    inputs.file(nativeLibraryFileProvider)
        .withPropertyName("nativeFfmSharedLibrary")
        .withPathSensitivity(PathSensitivity.NONE)
    doFirst {
        systemProperty(
            "barrieww.nativeLibraryPath",
            nativeLibraryFileProvider.get().absolutePath)
    }
}

tasks.jacocoTestReport {
    dependsOn(tasks.test, nativeIntegrationTest)
    mustRunAfter("demoTest")
    // Linux Vulkan cells run demoTest explicitly; Windows backend-neutral cells leave this
    // optional execution file absent and never resolve presentation symbols.
    executionData(tasks.test.get(), nativeIntegrationTest.get())
    executionData(layout.buildDirectory.file("jacoco/demoTest.exec"))
    reports {
        xml.required = true
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test, nativeIntegrationTest)
    mustRunAfter("demoTest")
    executionData(tasks.test.get(), nativeIntegrationTest.get())
    executionData(layout.buildDirectory.file("jacoco/demoTest.exec"))
    violationRules {
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.90".toBigDecimal()
            }
        }
    }
}

// ── Visible demo (ADR-0004): Java LWJGL/GLFW bootstrap around the Core presentation binding. ──
val lwjglVersion = "3.3.4"
val currentOperatingSystem = org.gradle.internal.os.OperatingSystem.current()
val currentArchitectureName = System.getProperty("os.arch").lowercase(Locale.ROOT)
val isX86_64Architecture = currentArchitectureName == "amd64" ||
    currentArchitectureName == "x86_64"
val isArm64Architecture = currentArchitectureName == "aarch64" ||
    currentArchitectureName == "arm64"
val lwjglNatives = when {
    currentOperatingSystem.isWindows && isX86_64Architecture -> "natives-windows"
    currentOperatingSystem.isWindows && isArm64Architecture -> "natives-windows-arm64"
    currentOperatingSystem.isLinux && isX86_64Architecture -> "natives-linux"
    currentOperatingSystem.isLinux && isArm64Architecture -> "natives-linux-arm64"
    currentOperatingSystem.isMacOsX && isArm64Architecture -> "natives-macos-arm64"
    currentOperatingSystem.isMacOsX && isX86_64Architecture -> "natives-macos"
    else -> throw GradleException(
        "The visible demo supports Windows/Linux/macOS on x86_64 or arm64 only: " +
            "${currentOperatingSystem.name}/${currentArchitectureName}")
}

val demo = sourceSets.create("demo") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
val namingCheck = sourceSets.create("namingCheck")

val demoTest = sourceSets.create("demoTest") {
    compileClasspath += sourceSets.main.get().output + demo.output
    runtimeClasspath += sourceSets.main.get().output + demo.output
}

configurations["demoImplementation"].extendsFrom(configurations.implementation.get())
configurations["demoTestImplementation"].extendsFrom(
    configurations["demoImplementation"], configurations.testImplementation.get())
configurations["demoTestRuntimeOnly"].extendsFrom(configurations.testRuntimeOnly.get())

dependencies {
    "demoImplementation"(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))
    "demoImplementation"("org.lwjgl:lwjgl")
    "demoImplementation"("org.lwjgl:lwjgl-glfw")
    "demoImplementation"("org.lwjgl:lwjgl-vulkan")
    "demoRuntimeOnly"("org.lwjgl:lwjgl::$lwjglNatives")
    "demoRuntimeOnly"("org.lwjgl:lwjgl-glfw::$lwjglNatives")
}

val demoTestTask = tasks.register<Test>("demoTest") {
    description = "Runs the demo presentation-runtime FFM binding tests."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = demoTest.output.classesDirs
    classpath = demoTest.runtimeClasspath
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    inputs.property(
        "nativeFfmSharedLibraryPath",
        providers.gradleProperty("barriewwNativeLibraryPath"))
    inputs.file(nativeLibraryFileProvider)
        .withPropertyName("nativeFfmSharedLibrary")
        .withPathSensitivity(PathSensitivity.NONE)
    doFirst {
        systemProperty(
            "barrieww.nativeLibraryPath",
            nativeLibraryFileProvider.get().absolutePath)
    }
}

tasks.register<JavaExec>("verifyNaming") {
    group = "verification"
    description = "Verifies project-owned Java identifier naming (spec §1.1)."
    classpath = namingCheck.output + namingCheck.runtimeClasspath
    mainClass = "BarriEww.Core.Tools.NamingConventionVerifier"
    args(
        layout.projectDirectory.file("scripts/NamingAllowlist.json").asFile.absolutePath,
        layout.projectDirectory.dir("src/main/java").asFile.absolutePath,
        layout.projectDirectory.dir("src/test/java").asFile.absolutePath,
        layout.projectDirectory.dir("src/demo/java").asFile.absolutePath,
        layout.projectDirectory.dir("src/demoTest/java").asFile.absolutePath,
        layout.projectDirectory.dir("src/namingCheck/java").asFile.absolutePath)
}

tasks.named("check") {
    dependsOn("verifyNaming")
}

tasks.register<JavaExec>("runVisibleDemo") {
    description = "Runs the visible cross-platform presentation demo (requires a display)."
    group = ApplicationPlugin.APPLICATION_GROUP
    mainClass = "BarriEww.Core.Demo.VisibleClearDemo"
    classpath = demo.runtimeClasspath
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    doFirst {
        systemProperty(
            "barrieww.nativeLibraryPath",
            nativeLibraryFileProvider.get().absolutePath)
    }
}
