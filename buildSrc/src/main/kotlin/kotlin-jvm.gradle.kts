// The code in this file is a convention plugin - a Gradle mechanism for sharing reusable build logic.
// `buildSrc` is a Gradle-recognized directory and every plugin there will be easily available in the rest of the build.
package buildsrc.convention

import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.tasks.testing.logging.TestLogEvent

// A precompiled script plugin has no generated `libs` accessor, so it reads the catalog through
// the extension. F-067: every version lives in `gradle/libs.versions.toml`.
val versionCatalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

fun catalogVersion(alias: String): String = versionCatalog.findVersion(alias).get().requiredVersion

plugins {
    // Apply the Kotlin JVM plugin to add support for Kotlin in JVM projects.
    kotlin("jvm")
    jacoco
    // F-066: the code style gates. Both plugins add their check task to `check`.
    id("org.jlleitschuh.gradle.ktlint")
    id("io.gitlab.arturbosch.detekt")
}

// F-066: ktlint reads `.editorconfig` at the root of the repository.
ktlint {
    version.set(catalogVersion("ktlintEngine"))
    // A generated source file is not written by a contributor, so it is not gated.
    filter {
        exclude { it.file.path.contains("/build/generated/") }
    }
    reporters {
        reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.PLAIN)
    }
}

// F-066: detekt reads one checked-in configuration for every module.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.files("config/detekt/detekt.yml"))
    // One baseline per module. A shared file would make two module tasks write the same path.
    baseline = rootProject.file("config/detekt/baseline-${project.name}.xml").takeIf { it.exists() }
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = "21"
    reports {
        html.required.set(true)
        xml.required.set(false)
        txt.required.set(false)
        sarif.required.set(false)
        md.required.set(false)
    }
}

tasks.withType<io.gitlab.arturbosch.detekt.DetektCreateBaselineTask>().configureEach {
    jvmTarget = "21"
    baseline.set(rootProject.file("config/detekt/baseline-${project.name}.xml"))
}

jacoco {
    // An older version reports a suspend function continuation as uncovered.
    toolVersion = catalogVersion("jacoco")
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

// Classes that carry no testable logic, or that only a running process exercises.
// TESTING.md names each exclusion and its reason.
val coverageExclusions = listOf(
    // F-070: an explicit class list, never a suffix pattern. A suffix pattern hid
    // DynamicTables, which carries the column mapping feature.
    "**/OutboxTable.class",
    "**/InboxTable.class",
    "**/SqlServerOutboxTable.class",
    "**/SqlServerInboxTable.class",
    "**/AppKt.class",
    "**/AppKt$*.class"
)

/**
 * The compiled classes of the module, with the excluded classes removed.
 *
 * The default class directories of the JaCoCo tasks are the whole main output, which also holds
 * the processed resources. A report has no reason to read a resource, and reading one makes
 * Gradle report a missing task dependency. The compiled classes alone are the right input.
 */
fun Project.coveredClassDirectories(): FileCollection {
    val mainClasses = extensions.getByType<SourceSetContainer>()
        .named("main").get().output.classesDirs
    return files(mainClasses.map { fileTree(it) { exclude(coverageExclusions) } })
        .builtBy(mainClasses)
}

tasks.jacocoTestReport {
    classDirectories.setFrom(coveredClassDirectories())
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.jacocoTestReport)

    classDirectories.setFrom(coveredClassDirectories())

    violationRules {
        // Per-module line coverage. Decision 3 of section 2A of hardening-doc.md sets it.
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.60".toBigDecimal()
            }
        }
    }
}

// Wire verification into check task
tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

kotlin {
    // F-042: Java 21 is the long term support release. A non-LTS release forces every adopter
    // onto a short-lived JDK.
    jvmToolchain(21)
}

// F-053: the build writes the project version into a resource of the core module. `BuildInfo`
// reads that resource, so the version metric never carries a stale literal.
if (project.name == "core") {
    val buildInfoDir = layout.buildDirectory.dir("generated/buildInfo/resources")

    val generateBuildInfo = tasks.register<WriteProperties>("generateBuildInfo") {
        group = "build"
        description = "Writes the Gradle project version into a resource"
        destinationFile.set(buildInfoDir.map { it.file("queuebox-build.properties") })
        property("version", rootProject.version.toString())
    }

    extensions.getByType<SourceSetContainer>().named("main") {
        // The directory carries a task output, so the builder declares the producing task.
        // Every consumer of the main resources then gets the dependency, not only
        // processResources.
        resources.srcDir(files(buildInfoDir).builtBy(generateBuildInfo))
    }
}

/**
 * Raises every transitive artifact that the security scan reports to the lowest release with no
 * HIGH or CRITICAL advisory. A constraint is not a dependency: it changes the version of an
 * artifact that something else already pulls in, and adds nothing to a module that pulls in
 * nothing. Most of these arrive through the embedded capture connector, which brings the Kafka
 * Connect runtime, and that runtime brings Jetty.
 *
 * The floors live in `gradle/libs.versions.toml`, so no version is written here. See F-067.
 */
dependencies {
    constraints {
        // `jackson-annotations` carries its own version line and publishes no matching release,
        // so it stays out. The advisories name the core and the databind artifacts, and the
        // databind release chooses the annotations version it needs.
        listOf(
            "com.fasterxml.jackson.core:jackson-core",
            "com.fasterxml.jackson.core:jackson-databind"
        ).forEach { add("implementation", "$it:${catalogVersion("jacksonFloor")}") }

        listOf(
            "tools.jackson.core:jackson-core",
            "tools.jackson.core:jackson-databind"
        ).forEach { add("implementation", "$it:${catalogVersion("jackson3Floor")}") }

        listOf(
            "io.netty:netty-buffer",
            "io.netty:netty-codec-base",
            "io.netty:netty-codec-compression",
            "io.netty:netty-codec-http",
            "io.netty:netty-codec-http2",
            "io.netty:netty-common",
            "io.netty:netty-handler",
            "io.netty:netty-resolver",
            "io.netty:netty-transport",
            "io.netty:netty-transport-classes-epoll",
            "io.netty:netty-transport-classes-kqueue",
            "io.netty:netty-transport-native-epoll",
            "io.netty:netty-transport-native-kqueue",
            "io.netty:netty-transport-native-unix-common"
        ).forEach { add("implementation", "$it:${catalogVersion("nettyFloor")}") }

        listOf(
            "org.apache.kafka:kafka-clients",
            "org.apache.kafka:connect-api",
            "org.apache.kafka:connect-file",
            "org.apache.kafka:connect-json",
            "org.apache.kafka:connect-runtime",
            "org.apache.kafka:connect-transforms"
        ).forEach { add("implementation", "$it:${catalogVersion("kafkaFloor")}") }

        listOf(
            "org.eclipse.jetty:jetty-alpn-client",
            "org.eclipse.jetty:jetty-client",
            "org.eclipse.jetty:jetty-http",
            "org.eclipse.jetty:jetty-io",
            "org.eclipse.jetty:jetty-security",
            "org.eclipse.jetty:jetty-server",
            "org.eclipse.jetty:jetty-session",
            "org.eclipse.jetty:jetty-util",
            "org.eclipse.jetty.ee10:jetty-ee10-servlet",
            "org.eclipse.jetty.ee10:jetty-ee10-servlets"
        ).forEach { add("implementation", "$it:${catalogVersion("jettyFloor")}") }

        add("implementation", "net.minidev:json-smart:${catalogVersion("jsonSmartFloor")}")
        add("implementation", "org.lz4:lz4-java:${catalogVersion("lz4Floor")}")
        add("implementation", "at.yawk.lz4:lz4-java:${catalogVersion("yawkLz4Floor")}")
        add("implementation", "org.codehaus.plexus:plexus-utils:${catalogVersion("plexusUtilsFloor")}")
        add("implementation", "org.xerial.snappy:snappy-java:${catalogVersion("snappyFloor")}")
    }
}

tasks.withType<Test>().configureEach {
    // Configure all test Gradle tasks to use JUnitPlatform.
    useJUnitPlatform()

    // F-053: a test asserts that the version metric tag equals the Gradle project version.
    systemProperty("queuebox.version", rootProject.version.toString())

    // Log information about all test results, not only the failed ones.
    testLogging {
        events(
            TestLogEvent.FAILED,
            TestLogEvent.PASSED,
            TestLogEvent.SKIPPED
        )
    }
}
