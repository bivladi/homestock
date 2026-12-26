import net.ltgt.gradle.errorprone.errorprone
import net.ltgt.gradle.nullaway.nullaway

// Rules shared by every Java project: Java version, formatting, static checks, tests.
plugins {
  java
  `jvm-test-suite`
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
  // Generated code is not ours to fix: it is rebuilt from contracts/ in every build.
  options.errorprone.excludedPaths = ".*/build/generated/.*"
  options.errorprone.nullaway {
    treatGeneratedAsUnannotated = true
    // Hibernate fills the fields of an entity after calling its empty constructor.
    externalInitAnnotations.add("jakarta.persistence.Entity")
    // Only production code. Tests often leave fields empty until a framework fills them.
    if (name != JavaPlugin.COMPILE_JAVA_TASK_NAME) disable()
  }
}

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
}

// Tests that need Docker, for example for Postgres. `just test-fast-java` leaves them out.
testing {
  suites {
    register<JvmTestSuite>("integrationTest") {
      useJUnitJupiter()
      dependencies {
        implementation(project())
      }
      targets.configureEach {
        testTask.configure { shouldRunAfter(tasks.named("test")) }
      }
    }
  }
}

// Integration tests use the same libraries as unit tests.
configurations.named("integrationTestImplementation") {
  extendsFrom(configurations.testImplementation.get())
}
configurations.named("integrationTestRuntimeOnly") {
  extendsFrom(configurations.testRuntimeOnly.get())
}

spotless {
  java {
    // Our sources only: generated code in build/ is never formatted or committed.
    target("src/**/*.java")
    googleJavaFormat()
  }
  kotlinGradle {
    ktlint()
  }
}
