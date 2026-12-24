import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.DetektCreateBaselineTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dep.mgmt)
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.kotlin.jpa)
    alias(libs.plugins.detekt)
    id("jacoco")
}

group = "com.f1chatter"
version = "0.0.1-SNAPSHOT"
java.sourceCompatibility = JavaVersion.VERSION_17

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.oauth2.client)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.kotlin.reflect)
    implementation(libs.kotlin.stdlib.jdk8)
    implementation(libs.kotlin.logging.jvm)
    implementation(libs.springdoc.openapi.starter.webmvc.ui)
    implementation(libs.persistence.api)
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation(libs.caffeine)

    // Outbound mail for email verification and password reset. The JavaMailSender
    // bean only exists when spring.mail.host is configured; MailService falls back
    // to logging the link so local development needs no SMTP server.
    implementation("org.springframework.boot:spring-boot-starter-mail")
    
    // JWT dependencies
    implementation("io.jsonwebtoken:jjwt-api:0.12.6")
    implementation("io.jsonwebtoken:jjwt-impl:0.12.6")
    implementation("io.jsonwebtoken:jjwt-jackson:0.12.6")
    
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.h2)
    
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.security.test)
    testImplementation(libs.h2)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.mockk)
    testImplementation(libs.springmockk)

    // ktlint-based formatting rules, run as part of detekt.
    detektPlugins(libs.detekt.formatting)
}

// Kotlin 2 replaced the kotlinOptions block with compilerOptions.
kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xjsr305=strict")
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStackTraces = true
    }
}

// Detekt 1.23.8 embeds the Kotlin 2.0.21 compiler and refuses to run against a
// different one. Our project is on Kotlin 2.2.0, and Gradle would otherwise
// align detekt's own classpath with it, so pin it back for detekt only. This
// affects how detekt parses our code, not how we compile it.
// See https://detekt.dev/docs/gettingstarted/gradle#dependencies
val detektKotlinVersion = "2.0.21"

configurations.matching { it.name.startsWith("detekt") }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") {
            useVersion(detektKotlinVersion)
        }
    }
}

detekt {
    toolVersion = libs.versions.detekt.get()
    // Our detekt.yml only states where it differs from detekt's own defaults.
    config.setFrom(files("detekt.yml"))
    buildUponDefaultConfig = true
    ignoreFailures = false
}

tasks.withType<Detekt>().configureEach {
    jvmTarget = JavaVersion.VERSION_17.toString()
    reports {
        html.required.set(true)
        xml.required.set(true)
        sarif.required.set(false)
        md.required.set(false)
        txt.required.set(false)
    }
}

tasks.withType<DetektCreateBaselineTask>().configureEach {
    jvmTarget = JavaVersion.VERSION_17.toString()
}

// Test sources get detekt.yml plus a small set of documented overrides, rather
// than a looser project-wide config.
tasks.named<Detekt>("detektTest") {
    config.setFrom(files("detekt.yml", "detekt-test.yml"))
}

// The plain `detekt` task analyses sources without a compile classpath, so every
// rule that needs type information silently skips. `detektMain` and `detektTest`
// do get the classpath, so those are the ones `check` and `detektAll` run.
tasks.named("detekt") { enabled = false }

// `./gradlew detektFormat` rewrites what the ktlint-based rules can fix by
// themselves (indentation, trailing space, import order, ...). It changes files,
// so it is deliberately not part of `check`.
val detektFormat by tasks.registering(Detekt::class) {
    group = "formatting"
    description = "Applies the autocorrectable detekt rules to main and test sources."
    setSource(files("src/main/kotlin", "src/test/kotlin"))
    config.setFrom(files("detekt.yml"))
    buildUponDefaultConfig = true
    autoCorrect = true
    ignoreFailures = true
    reports {
        html.required.set(false)
        xml.required.set(false)
        sarif.required.set(false)
        md.required.set(false)
        txt.required.set(false)
    }
}

val detektAll by tasks.registering {
    group = "verification"
    description = "Runs detekt with type resolution over main and test sources."
    dependsOn(tasks.named("detektMain"), tasks.named("detektTest"))
}

tasks.named("check") {
    dependsOn(detektAll)
}

// Spring Boot's `jar` task produces an extra `-plain.jar` next to the executable bootJar. Nothing
// uses it, and its presence makes `build/libs/*.jar` ambiguous — which breaks the Dockerfiles that
// copy the artifact by glob.
tasks.named<Jar>("jar") {
    enabled = false
}

jacoco {
    toolVersion = "0.8.11"
}

tasks.named<JacocoReport>("jacocoTestReport").configure {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}