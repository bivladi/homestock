plugins {
  id("homestock.java-conventions")
  `java-test-fixtures`
  alias(libs.plugins.spring.boot)
}

dependencies {
  implementation(platform(libs.spring.boot.bom))
  implementation(libs.spring.boot.starter.actuator)
  implementation(libs.spring.boot.starter.flyway)
  implementation(libs.spring.boot.starter.jdbc)
  implementation(libs.spring.boot.starter.security.oauth2.resource.server)
  implementation(libs.spring.boot.starter.webmvc)
  runtimeOnly(libs.flyway.postgresql)
  runtimeOnly(libs.postgresql)

  // Signed tokens and a key server for tests, shared by both test suites.
  testFixturesImplementation(platform(libs.spring.boot.bom))
  testFixturesImplementation(libs.spring.boot.starter.security.oauth2.resource.server)

  testImplementation(libs.spring.boot.starter.webmvc.test)
  testImplementation(libs.testcontainers.junit.jupiter)
  testImplementation(libs.testcontainers.postgresql)
}

// The name the Dockerfile copies.
tasks.bootJar { archiveFileName = "app.jar" }
