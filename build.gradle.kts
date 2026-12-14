plugins {
    // To optionally create a shadow/fat jar that bundle up any non-core dependencies
    id("com.gradleup.shadow") version "8.3.5"
    // QuPath Gradle extension convention plugin
    id("qupath-conventions")
    // Code formatting (like Black for Python)
    id("com.diffplug.spotless") version "7.0.2"
    // Static bug detection
    id("com.github.spotbugs") version "6.5.0"
}

// Configure your extension here
qupathExtension {
    name = "qupath-extension-ppm"
    group = "io.github.uw-loci"
    version = "0.3.0"
    description = "Polarized light microscopy (PPM) modality extension for QuPath/QPSC"
    automaticModule = "io.github.uw.loci.extension.ppm"
}

allprojects {
    repositories {
        mavenLocal() // Checks your local Maven repository first (for QPSC dependency)
        mavenCentral()
        maven {
            name = "SciJava"
            url = uri("https://maven.scijava.org/content/repositories/releases")
        }
        maven {
            name = "OME-Artifacts"
            url = uri("https://artifacts.openmicroscopy.org/artifactory/maven/")
        }
        maven {
            name = "OME"
            url = uri("https://repo.openmicroscopy.org/artifactory/ome-releases")
        }
    }
}

dependencies {
    // Main dependencies for most QuPath extensions
    shadow(libs.bundles.qupath)
    shadow(libs.bundles.logging)
    shadow(libs.qupath.fxtras)
    shadow(libs.snakeyaml)
    shadow(libs.gson)
    shadow(libs.bundles.groovy)
    // Icons for the QPSC window kit (chips, cards, warnings); QuPath ships them at runtime
    shadow(libs.bundles.ikonli)

    // Depend on QPSC for ModalityHandler, ModalityRegistry, socket client, config manager
    shadow("io.github.uw-loci:qupath-extension-qpsc:0.15.0")

    // Appose -- embedded Python environment for PPM analysis (ppm_library)
    implementation("org.apposed:appose:0.12.0")

    // For testing
    testImplementation(libs.bundles.qupath)
    testImplementation("io.github.qupath:qupath-app:0.7.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
    testImplementation("org.assertj:assertj-core:3.24.2")
    testImplementation(libs.bundles.logging)
    testImplementation(libs.qupath.fxtras)
    testImplementation(libs.bundles.ikonli)
    // Window render tests: the QPSC kit, its render audit (test fixtures) and a JavaFX toolkit
    testImplementation("io.github.uw-loci:qupath-extension-qpsc:0.15.0")
    testImplementation(testFixtures("io.github.uw-loci:qupath-extension-qpsc:0.15.0"))
    // QPSC classes reached from tests reference QuPath's Bio-Formats extension, which QuPath supplies at runtime
    testRuntimeOnly("io.github.qupath:qupath-extension-bioformats:0.7.0")
    testImplementation("org.openjfx:javafx-base:17.0.2")
    testImplementation("org.openjfx:javafx-graphics:17.0.2")
    testImplementation("org.openjfx:javafx-controls:17.0.2")
    testImplementation("org.mockito:mockito-core:5.14.2")
    testImplementation("org.mockito:mockito-junit-jupiter:5.14.2")
}

// Merge META-INF/services files so ServiceLoader discovers Appose implementations
tasks.shadowJar {
    mergeServiceFiles()
}

// Python bytecode caches are a local side effect of running the bundled Appose
// scripts (importing them, py_compile, an editor). They must never ship in the
// jar -- a stale run_perpendicularity.cpython-312.pyc did exactly that. The
// .gitignore keeps them out of git; this keeps them out of the build.
tasks.processResources {
    exclude("**/__pycache__/**", "**/*.pyc", "**/*.pyo")
}

// For troubleshooting deprecation warnings
tasks.withType<JavaCompile> {
    // Emit Java 21 bytecode (class 65) so the jar loads on QuPath 0.7's Java 21 runtime,
    // regardless of the build JDK.
    options.release.set(21)
    options.compilerArgs.add("-Xlint:deprecation")
    options.compilerArgs.add("-Xlint:unchecked")
}

// QuPath 0.7.0's maven artifacts are published as requiring JVM 25 (org.gradle.jvm.version=25),
// even though the QuPath app runs on Java 21. options.release=21 above makes Gradle resolve a
// JVM-21-compatible classpath, which then rejects those JVM-25 artifacts. Force the resolution
// classpaths to request JVM 25 so the deps resolve; the bytecode target (21) is unaffected, so
// the jar still loads on Java 21. (Upstream QuPath metadata bug; remove if/when fixed.)
configurations.configureEach {
    if (isCanBeResolved) {
        attributes {
            attribute(org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
        }
    }
}

tasks.test {
    useJUnitPlatform()
    // Each test is logged as it starts and ends, so a CI log shows which test was running
    // if the test JVM dies.
    testLogging {
        events("started", "passed", "skipped", "failed")
    }
    doFirst {
        val cp = classpath.files
        val fxJars = cp.filter { it.name.startsWith("javafx-") }
        if (fxJars.isNotEmpty()) {
            classpath = files(cp - fxJars)
            jvmArgs(
                "--module-path", fxJars.joinToString(File.pathSeparator),
                "--add-modules", "javafx.base,javafx.graphics,javafx.controls",
                "--add-opens", "javafx.graphics/javafx.stage=ALL-UNNAMED"
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Spotless -- auto-formatting
// ---------------------------------------------------------------------------
spotless {
    java {
        target("src/**/*.java")
        palantirJavaFormat("2.90.0")
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// ---------------------------------------------------------------------------
// ASCII-only enforcement (CLAUDE.md policy: no chars > 0x7F in Java sources).
// Prevents the recurring Windows cp1252 encoding failures.
// ---------------------------------------------------------------------------
tasks.register("checkAsciiOnly") {
    description = "Fails if any Java source file contains non-ASCII characters (> 0x7F)"
    group = "verification"
    val srcDirs = fileTree("src") { include("**/*.java") }
    inputs.files(srcDirs)
    doLast {
        val violations = mutableListOf<String>()
        srcDirs.forEach { file ->
            file.readText().lines().forEachIndexed { idx, line ->
                line.forEachIndexed { col, ch ->
                    if (ch.code > 0x7F) {
                        violations.add(
                            "${file.relativeTo(projectDir)}:${idx + 1}:${col + 1}  " +
                            "'$ch' (U+${"04X".format(ch.code)})"
                        )
                    }
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Non-ASCII characters found (will break on Windows cp1252):\n" +
                violations.joinToString("\n")
            )
        }
        logger.lifecycle("checkAsciiOnly: all Java sources are ASCII-clean")
    }
}
tasks.named("check") { dependsOn("checkAsciiOnly") }

// ---------------------------------------------------------------------------
// SpotBugs -- static bug detection
// ---------------------------------------------------------------------------
spotbugs {
    effort.set(com.github.spotbugs.snom.Effort.MAX)
    reportLevel.set(com.github.spotbugs.snom.Confidence.HIGH)
    excludeFilter.set(file("config/spotbugs/exclude.xml"))
}

tasks.withType<com.github.spotbugs.snom.SpotBugsTask>().configureEach {
    reports.create("html") { required.set(true) }
}
