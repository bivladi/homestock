// Formatting of the build scripts that belong to no Java project.
plugins {
  id("com.diffplug.spotless")
}

spotless {
  kotlinGradle {
    target("*.gradle.kts", "build-logic/*.gradle.kts", "build-logic/src/**/*.gradle.kts")
    ktlint()
  }
}
