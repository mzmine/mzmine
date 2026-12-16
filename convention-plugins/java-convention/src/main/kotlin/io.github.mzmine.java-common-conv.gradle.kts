/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */

plugins {
    java
}

// default group that all modules will use
// in build.gradle use group = "${group}.subunit" to add another subunit to this group
group = "io.github.mzmine"

// https://github.com/gradle/gradle/issues/15383
val libs = versionCatalogs.named("libs")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.findVersion("jdk").get().strictVersion)
    }
}

configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.apache.logging.log4j") {
            useVersion(libs.findVersion("log4j.core").get().preferredVersion)  // strict version
            because("patch all transitive dependencies to latest version")
        }

        if (requested.group == "org.apache.httpcomponents" && requested.name in setOf(
                "httpclient",
                "httpcore"
            )
        ) {
            useVersion(libs.findVersion(requested.name).get().requiredVersion)
            because("netcdf requests httpclient 4.2.x; a single version keeps IntelliJ from loading it before keycloak's 4.5.x")
        }

        /*if (requested.group == "org.apache.xmlgraphics") { // currently not needed, but may be requiredto enforce a single batik version in the future
            if (requested.name != "xmlgraphics-commons") { // different dependency version than batik itself
                val goodVersion = libs.findVersion("batik").get().requiredVersion
                useVersion(goodVersion) // strict version
                because("Replacing batik version " + requested.version + " with " + goodVersion)
            }
        }*/
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // issue type safe access to libs is not implemented
    // https://github.com/gradle/gradle/issues/15383
    implementation(libs.findBundle("default-convention").get())
    // tests
    testImplementation(libs.findLibrary("junit.jupiter").get())
    testRuntimeOnly(libs.findLibrary("junit.platform").get())
    testImplementation(libs.findLibrary("mockito").get())
}

tasks.compileJava {
    val compilerArgs = options.compilerArgs
    compilerArgs.add("--enable-preview")
    options.encoding = "UTF-8"
}

tasks {
    withType<JavaCompile>().configureEach {
        val compilerArgs = options.compilerArgs
        compilerArgs.add("--enable-preview")
        options.encoding = "UTF-8"
    }
    withType<JavaExec>().configureEach {
        jvmArgs("--enable-preview")
    }

    test {
        useJUnitPlatform()
        testLogging {
            events("passed", "skipped", "failed")
        }
        jvmArgs("--enable-preview")
    }
}
