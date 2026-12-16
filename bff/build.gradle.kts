plugins {
  id("homestock.java-conventions")
  alias(libs.plugins.spring.boot)
}

dependencies {
  implementation(platform(libs.spring.boot.bom))
  implementation(libs.spring.boot.starter.actuator)
  implementation(libs.spring.boot.starter.webmvc)

  testImplementation(libs.spring.boot.starter.webmvc.test)
}
