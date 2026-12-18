plugins {
  id("homestock.java-conventions")
  alias(libs.plugins.spring.boot)
}

dependencies {
  implementation(platform(libs.spring.boot.bom))
  implementation(platform(libs.spring.cloud.bom))
  implementation(libs.spring.boot.starter.actuator)
  implementation(libs.spring.boot.starter.flyway)
  implementation(libs.spring.boot.starter.security.oauth2.client)
  implementation(libs.spring.boot.starter.session.jdbc)
  implementation(libs.spring.boot.starter.webmvc)
  implementation(libs.spring.cloud.starter.gateway.server.webmvc)
  runtimeOnly(libs.flyway.postgresql)
  runtimeOnly(libs.postgresql)

  testImplementation(libs.spring.boot.starter.webmvc.test)
  testImplementation(libs.spring.security.test)
  testImplementation(libs.testcontainers.junit.jupiter)
  testImplementation(libs.testcontainers.postgresql)
}

// The name the Dockerfile copies.
tasks.bootJar { archiveFileName = "app.jar" }
