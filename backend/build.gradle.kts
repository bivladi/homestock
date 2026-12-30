plugins {
  id("homestock.java-conventions")
  `java-test-fixtures`
  alias(libs.plugins.spring.boot)
  alias(libs.plugins.openapi.generator)
}

dependencies {
  implementation(platform(libs.spring.boot.bom))
  implementation(libs.spring.boot.starter.actuator)
  implementation(libs.spring.boot.starter.data.jpa)
  implementation(libs.spring.boot.starter.flyway)
  implementation(libs.spring.boot.starter.mail)
  implementation(libs.spring.boot.starter.security.oauth2.resource.server)
  implementation(libs.spring.boot.starter.validation)
  implementation(libs.spring.boot.starter.webmvc)
  runtimeOnly(libs.flyway.postgresql)
  runtimeOnly(libs.postgresql)

  // Keeps events in the database until a listener has handled them (ADR 3). Also brings
  // @NamedInterface.
  implementation(platform(libs.spring.modulith.bom))
  implementation(libs.spring.modulith.starter.jdbc)

  // Writes the mappers between the contract, the input ports and the domain (ADR 8).
  implementation(libs.mapstruct)
  annotationProcessor(libs.mapstruct.processor)

  // Signed tokens and a key server for tests, shared by both test suites.
  testFixturesImplementation(platform(libs.spring.boot.bom))
  testFixturesImplementation(libs.spring.boot.starter.security.oauth2.resource.server)

  // Module and layer boundaries, checked in ArchitectureTest.
  testImplementation(platform(libs.spring.modulith.bom))
  testImplementation(libs.spring.modulith.starter.test)
  testImplementation(libs.archunit.junit5)
  testImplementation(libs.spring.boot.starter.webmvc.test)
  testImplementation(libs.testcontainers.junit.jupiter)
  testImplementation(libs.testcontainers.postgresql)
}

// Interfaces and records for the API, from the contract the web app is generated from too.
// The output is rebuilt in every build and never committed.
val generatedApi = layout.buildDirectory.dir("generated/openapi")

openApiGenerate {
  generatorName = "spring"
  inputSpec = rootProject.layout.projectDirectory.file("contracts/openapi.yaml")
  outputDir = generatedApi
  apiPackage = "dev.homestock.contract"
  modelPackage = "dev.homestock.contract"
  generateApiTests = false
  generateModelTests = false
  generateApiDocumentation = false
  generateModelDocumentation = false
  globalProperties = mapOf("apis" to "", "models" to "", "supportingFiles" to "false")
  configOptions =
    mapOf(
      "interfaceOnly" to "true",
      "useSpringBoot4" to "true",
      "useJackson3" to "true",
      "useRecords" to "true",
      "useTags" to "true",
      "useResponseEntity" to "true",
      "openApiNullable" to "false",
      // A list that was not sent stays null, so a PATCH can tell it from an empty one.
      "containerDefaultToNull" to "true",
      "useBeanValidation" to "true",
      "documentationProvider" to "none",
      "annotationLibrary" to "none",
      "skipDefaultInterface" to "true",
      "hideGenerationTimestamp" to "true",
      "sourceFolder" to "",
    )
}

sourceSets.main {
  java.srcDir(generatedApi)
}

tasks.compileJava {
  dependsOn(tasks.openApiGenerate)
  options.compilerArgs.addAll(
    listOf(
      "-Amapstruct.defaultComponentModel=spring",
      "-Amapstruct.defaultInjectionStrategy=constructor",
      // A field without a counterpart fails the build.
      "-Amapstruct.unmappedTargetPolicy=ERROR",
      // The same sources give the same output.
      "-Amapstruct.suppressGeneratorTimestamp=true",
    ),
  )
}

// The name the Dockerfile copies.
tasks.bootJar { archiveFileName = "app.jar" }
