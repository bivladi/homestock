package dev.homestock;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** The module and layer boundaries in backend/AGENTS.md. */
class ArchitectureTest {
  static JavaClasses classes;

  @BeforeAll
  static void importClasses() {
    classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("dev.homestock");
  }

  @Test
  void modulesUseOnlyEachOthersPublicTypes() {
    ApplicationModules.of(HomestockApplication.class).verify();
  }

  @Test
  void domainRulesDependOnNoFrameworkDatabaseOrContract() {
    noClasses()
        .that()
        .resideInAPackage("dev.homestock.*.domain..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.springframework..",
            "jakarta.persistence..",
            "org.hibernate..",
            "java.sql..",
            "dev.homestock.contract..")
        .check(classes);
  }

  /** Repositories use Spring Data JPA (ADR 5). */
  @Test
  void noClassTalksToTheDatabaseThroughJdbc() {
    noClasses()
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("org.springframework.jdbc..", "java.sql..")
        .check(classes);
  }

  @Test
  void applicationUsesDomainTypesNotTheContract() {
    noClasses()
        .that()
        .resideInAPackage("dev.homestock.*.application..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("dev.homestock.contract..")
        .check(classes);
  }

  /** The layer rule below checks only classes inside the four layers. */
  @Test
  void classesOutsideTheLayersUseNoApiOrInfrastructure() {
    noClasses()
        .that()
        .resideOutsideOfPackages(
            "dev.homestock.*.api..",
            "dev.homestock.*.application..",
            "dev.homestock.*.domain..",
            "dev.homestock.*.infrastructure..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("dev.homestock.*.api..", "dev.homestock.*.infrastructure..")
        .check(classes);
  }

  @Test
  void layersDependInwardOnly() {
    layeredArchitecture()
        .consideringOnlyDependenciesInLayers()
        // A module may lack a layer, for example identity has no application layer.
        .withOptionalLayers(true)
        .layer("Api")
        .definedBy("dev.homestock.*.api..")
        .layer("Application")
        .definedBy("dev.homestock.*.application..")
        .layer("Domain")
        .definedBy("dev.homestock.*.domain..")
        .layer("Infrastructure")
        .definedBy("dev.homestock.*.infrastructure..")
        .whereLayer("Api")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("Infrastructure")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("Application")
        .mayOnlyBeAccessedByLayers("Api")
        .whereLayer("Domain")
        .mayOnlyBeAccessedByLayers("Api", "Application", "Infrastructure")
        .check(classes);
  }
}
