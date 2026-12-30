import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.io.IOException
import java.net.URI

plugins {
    val kotlinVersion = "2.5.0"

    kotlin("jvm") version kotlinVersion
    kotlin("plugin.spring") version kotlinVersion
    id("org.springframework.boot") version "4.2.1"
    id("io.spring.dependency-management") version "1.1.7"
    id("org.openapi.generator") version "7.14.0"
    id("com.diffplug.spotless") version "8.12.0"
    jacoco
}

group = "com.github.melancholic"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-restclient")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-opentelemetry")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("io.github.oshai:kotlin-logging-jvm:8.0.7")
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation("com.fasterxml.uuid:java-uuid-generator:5.2.0")

    implementation("org.xerial:sqlite-jdbc:3.53.4.0")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testImplementation("org.wiremock:wiremock-standalone:3.13.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val coreApiVersion: String by project
val coreSpecOverride = providers.gradleProperty("coreSpec")
val generatedContract = layout.buildDirectory.dir("generated/fintrace-core")
val downloadedCoreSpec = layout.buildDirectory.file("core-api/$coreApiVersion/openapi.json")

val fetchCoreSpec by tasks.registering {
    description = "Downloads Core's OpenAPI spec for coreApiVersion."
    onlyIf { !coreSpecOverride.isPresent }
    inputs.property("coreApiVersion", coreApiVersion)
    outputs.file(downloadedCoreSpec)
    doLast {
        val url = "https://github.com/fintrace-project/fintrace-core/releases/download/" +
            "v$coreApiVersion/openapi.json"
        val target = downloadedCoreSpec.get().asFile.apply { parentFile.mkdirs() }
        try {
            URI(url).toURL()
                .openStream()
                .use { input -> target.outputStream().use { input.copyTo(it) } }
        } catch (e: IOException) {
            target.delete()
            throw GradleException(
                "Cannot fetch $url - is Core v$coreApiVersion released? Use -PcoreSpec=<path> for an unreleased spec.",
                e
            )
        }
    }
}

openApiGenerate {
    generatorName = "kotlin"
    inputSpec =
        coreSpecOverride.map { file(it).path }.orElse(downloadedCoreSpec.map { it.asFile.path })
    outputDir = generatedContract.get().asFile.path
    modelPackage = "com.github.melancholic.fintrace.importer.contract"
    modelFilesConstrainedTo = listOf(
        "ImportEnvelopRequest", "ImportPayloadRequest", "ImportAccountRequest",
        "ImportCategoryRequest", "ImportOperationRequest", "ImportTransferRequest",
        "ImportTransferLegRequest",
        "ImportBalanceAnchorRequest", "ImportDiagnosticRequest", "ImportJobResponse",
        "ImportDiagnosticDTO", "ImportProblemDTO", "WorkspaceResponse",
        "CategoryKind", "OperationKind", "WorkspaceStatus", "EntityType", "ImportJobStatus",
        "ImportDiagnosticCode", "ImportDiagnosticSeverity", "ImportProblemCode",
    )
    generateModelDocumentation = false
    generateModelTests = false
    configOptions = mapOf(
        "serializationLibrary" to "jackson",
        "dateLibrary" to "java8",
        "enumPropertyNaming" to "UPPERCASE",
        "sourceFolder" to "src/main/kotlin",
    )
}

sourceSets.main {
    kotlin.srcDir(generatedContract.map { it.dir("src/main/kotlin") })
}

tasks.openApiGenerate {
    dependsOn(fetchCoreSpec)
}

tasks.compileKotlin {
    dependsOn(tasks.openApiGenerate)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}

// The explicit path makes .editorconfig a task input: otherwise a daemon keeps formatting by stale rules.
// The generated contract lives under build/, so the src/ target keeps it out.
spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint("1.8.0").setEditorConfigPath(file(".editorconfig"))
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint("1.8.0").setEditorConfigPath(file(".editorconfig"))
    }
}

// A local build formats, so what gets committed is formatted; CI only checks,
// or unformatted code would pass.
if (System.getenv("CI") == null) {
    tasks.withType<KotlinCompile>().configureEach {
        dependsOn(tasks.spotlessApply)
    }
}

val generateSyntheticDumps by tasks.registering(JavaExec::class) {
    description =
        "Regenerates the committed synthetic MOK dumps and their expected values; -Pmok also writes binary .mok dumps."
    group = "verification"
    classpath =
        sourceSets.test.get().output.classesDirs + sourceSets.main.get().output +
        configurations.testRuntimeClasspath.get()
    mainClass = "com.github.melancholic.fintrace.importer.generator.GenerateSyntheticDumpsKt"
    args(layout.projectDirectory.dir("src/test/resources/synthetic").asFile.path)
    if (providers.gradleProperty("mok").isPresent) {
        args(layout.buildDirectory.dir("synthetic").get().asFile.path)
    }
}

tasks.processTestResources {
    mustRunAfter(generateSyntheticDumps)
}

tasks.jar {
    enabled = false
}

springBoot {
    buildInfo { excludes = setOf("time") }
}

jacoco {
    toolVersion = "0.8.13"
}

tasks.test {
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
    classDirectories.setFrom(
        files(
            classDirectories.files.map {
                fileTree(it) { exclude("**/importer/contract/**") }
            }
        )
    )
}
