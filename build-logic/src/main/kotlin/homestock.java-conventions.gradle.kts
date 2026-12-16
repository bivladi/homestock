// Rules shared by every Java project: Java version, formatting, static checks, tests.
plugins {
  java
  id("com.diffplug.spotless")
  id("net.ltgt.errorprone")
}

val catalog = versionCatalogs.named("libs")

java {
  toolchain {
    languageVersion = JavaLanguageVersion.of(catalog.findVersion("java").get().requiredVersion)
  }
}

dependencies {
  errorprone(catalog.findLibrary("errorprone-core").get())
}

tasks.withType<JavaCompile>().configureEach {
  options.encoding = "UTF-8"
  options.compilerArgs.add("-parameters")
}

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
}

spotless {
  java {
    googleJavaFormat()
  }
  kotlinGradle {
    ktlint()
  }
}
