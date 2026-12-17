import net.ltgt.gradle.errorprone.errorprone
import net.ltgt.gradle.nullaway.nullaway

// Rules shared by every Java project: Java version, formatting, static checks, tests.
plugins {
  java
  id("com.diffplug.spotless")
  id("net.ltgt.errorprone")
  id("net.ltgt.nullaway")
}

val catalog = versionCatalogs.named("libs")

java {
  toolchain {
    languageVersion = JavaLanguageVersion.of(catalog.findVersion("java").get().requiredVersion)
  }
}

dependencies {
  errorprone(catalog.findLibrary("errorprone-core").get())
  errorprone(catalog.findLibrary("nullaway").get())

  // Provides @Nullable. Spring Boot's platform, which every project uses, sets the version.
  compileOnly(catalog.findLibrary("jspecify").get())
}

// Refuses code that could throw a NullPointerException. Mark a value that may be null @Nullable.
nullaway {
  annotatedPackages.add("dev.homestock")
  jspecifyMode = true
  error()
}

tasks.withType<JavaCompile>().configureEach {
  options.encoding = "UTF-8"
  options.compilerArgs.add("-parameters")
  options.errorprone.nullaway {
    treatGeneratedAsUnannotated = true
    // Only production code. Tests often leave fields empty until a framework fills them.
    if (name != JavaPlugin.COMPILE_JAVA_TASK_NAME) disable()
  }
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
