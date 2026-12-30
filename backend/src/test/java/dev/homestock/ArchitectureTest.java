package dev.homestock;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.Repository;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The module boundaries and the ports and adapters in backend/AGENTS.md. */
class ArchitectureTest {
  static final DescribedPredicate<JavaAnnotation<?>> MANDATORY_TRANSACTION =
      describe(
          "@Transactional(propagation = MANDATORY)",
          annotation ->
              annotation.getRawType().isEquivalentTo(Transactional.class)
                  && annotation.as(Transactional.class).propagation() == Propagation.MANDATORY);

  static JavaClasses app;

  @BeforeAll
  static void importClasses() {
    app =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("dev.homestock");
  }

  @Test
  void modulesUseOnlyEachOthersPublicTypes() {
    ApplicationModules.of(HomestockApplication.class).verify();
  }

  /**
   * A class in any other package would escape the rules below. New modules are covered without a
   * change here. Only configuration, generated code, text rules and the application class have no
   * such parts.
   */
  @Test
  void everyClassHasAPlace() {
    classes()
        .that()
        .resideOutsideOfPackages(
            "dev.homestock",
            "dev.homestock.security..",
            "dev.homestock.contract..",
            "dev.homestock.text")
        .should()
        .resideInAnyPackage(
            "dev.homestock.*.adapter.in.*",
            "dev.homestock.*.adapter.out.*",
            "dev.homestock.*.adapter.out.persistence.entity",
            "dev.homestock.*.adapter.out.persistence.repository",
            "dev.homestock.*.application.port.in",
            "dev.homestock.*.application.port.in.command",
            "dev.homestock.*.application.port.in.view",
            "dev.homestock.*.application.port.out",
            "dev.homestock.*.application.service",
            "dev.homestock.*.domain.model",
            "dev.homestock.*.domain.enums",
            "dev.homestock.*.domain.exception",
            "dev.homestock.*.domain.policy")
        .check(app);
  }

  @Test
  void domainUsesOnlyTheDomain() {
    classes()
        .that()
        .resideInAPackage("dev.homestock.*.domain..")
        .should()
        .onlyDependOnClassesThat(
            resideInAnyPackage(
                    "dev.homestock.*.domain..", "dev.homestock.text", "java..", "org.jspecify..")
                .and(not(resideInAPackage("java.sql.."))))
        .check(app);
  }

  @Test
  void domainIsSplitByKind() {
    noClasses().should().resideInAPackage("dev.homestock.*.domain").check(app);
    classes().that().resideInAPackage("dev.homestock.*.domain.enums").should().beEnums().check(app);
    classes()
        .that()
        .resideInAPackage("dev.homestock.*.domain..")
        .and()
        .areEnums()
        .should()
        .resideInAPackage("dev.homestock.*.domain.enums")
        .check(app);
    classes()
        .that()
        .resideInAPackage("dev.homestock.*.domain.exception")
        .should()
        .beAssignableTo(RuntimeException.class)
        .check(app);
    classes()
        .that()
        .resideInAPackage("dev.homestock.*.domain..")
        .and()
        .areAssignableTo(Throwable.class)
        .should()
        .resideInAPackage("dev.homestock.*.domain.exception")
        .check(app);
  }

  /** A record in a port package carries that port's data. */
  @Test
  void portsAreInterfacesOrRecords() {
    classes()
        .that()
        .resideInAPackage("dev.homestock.*.application.port..")
        .should()
        .beInterfaces()
        .orShould()
        .beRecords()
        .check(app);
    classes()
        .that()
        .resideInAPackage("dev.homestock.*.application.port..")
        .should()
        .onlyDependOnClassesThat()
        .resideInAnyPackage(
            "dev.homestock.*.application.port..",
            "dev.homestock.*.domain..",
            "java..",
            "org.jspecify..",
            // @NamedInterface, on the port packages that other modules may use.
            "org.springframework.modulith")
        .check(app);
  }

  /** What is asked is a command, what is answered is a view. The ports stand alone. */
  @Test
  void inputPortsKeepTheirRecordsApart() {
    classes()
        .that()
        .resideInAPackage("dev.homestock.*.application.port.in")
        .should()
        .beInterfaces()
        .check(app);
    classes()
        .that()
        .resideInAnyPackage(
            "dev.homestock.*.application.port.in.command",
            "dev.homestock.*.application.port.in.view")
        .should()
        .beRecords()
        .check(app);
  }

  /**
   * A change inside the domain stops at the services (ADR 8). Enums and exceptions may pass: their
   * names are the words and codes of the contract.
   */
  @Test
  void webAndInputPortsKnowNoDomainModel() {
    noClasses()
        .that()
        .resideInAnyPackage(
            "dev.homestock.*.adapter.in.web..", "dev.homestock.*.application.port.in..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("dev.homestock.*.domain.model..", "dev.homestock.*.domain.policy..")
        .check(app);
  }

  @Test
  void applicationUsesNoAdapterContractOrDatabase() {
    noClasses()
        .that()
        .resideInAPackage("dev.homestock.*.application..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "dev.homestock.*.adapter..",
            "dev.homestock.contract..",
            "jakarta.persistence..",
            "org.hibernate..",
            "org.springframework.data..",
            "org.springframework.web..")
        .check(app);
  }

  /** Who is calling comes through an output port, so services can be tested without Spring. */
  @Test
  void applicationReadsNoSecurityContext() {
    noClasses()
        .that()
        .resideInAPackage("dev.homestock.*.application..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("org.springframework.security..")
        .check(app);
  }

  @Test
  void webAdaptersUseNoPersistence() {
    noClasses()
        .that()
        .resideInAPackage("dev.homestock.*.adapter.in..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "dev.homestock.*.adapter.out..", "dev.homestock.*.application.port.out..")
        .check(app);
  }

  @Test
  void controllersCallInputPorts() {
    noClasses()
        .that()
        .resideInAPackage("dev.homestock.*.adapter.in..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("dev.homestock.*.application.service..")
        .check(app);
  }

  /**
   * Transactions start in application.service. A persistence adapter refuses to run without one.
   * Annotations that contain @Transactional count too, such as @ApplicationModuleListener.
   */
  @Test
  void persistenceAdaptersNeedATransaction() {
    classes()
        .that()
        .resideInAPackage("dev.homestock.*.adapter.out.persistence")
        .should()
        .haveSimpleNameEndingWith("PersistenceAdapter")
        .andShould()
        .beAnnotatedWith(MANDATORY_TRANSACTION)
        .check(app);
    noClasses()
        .that()
        .resideOutsideOfPackages(
            "dev.homestock.*.application.service", "dev.homestock.*.adapter.out.persistence")
        .should()
        .beMetaAnnotatedWith(Transactional.class)
        .check(app);
    noMethods()
        .that()
        .areDeclaredInClassesThat(not(resideInAPackage("dev.homestock.*.application.service")))
        .should()
        .beMetaAnnotatedWith(Transactional.class)
        .check(app);
    noClasses().should().dependOnClassesThat().resideInAPackage("jakarta.transaction..").check(app);
  }

  /** The application calls output adapters. They never call back in. */
  @Test
  void outputAdaptersCallNothingInward() {
    noClasses()
        .that()
        .resideInAPackage("dev.homestock.*.adapter.out..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "dev.homestock.*.adapter.in..",
            "dev.homestock.*.application.port.in..",
            "dev.homestock.*.application.service..",
            "dev.homestock.contract..")
        .check(app);
  }

  /** They are public only because their adapter is in another package. */
  @Test
  void entitiesAndSpringDataStayInPersistence() {
    noClasses()
        .that()
        .resideOutsideOfPackage("dev.homestock.*.adapter.out.persistence..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "dev.homestock.*.adapter.out.persistence.entity..",
            "dev.homestock.*.adapter.out.persistence.repository..")
        .check(app);
    classes()
        .that()
        .areAnnotatedWith(Entity.class)
        .should()
        .resideInAPackage("dev.homestock.*.adapter.out.persistence.entity")
        .check(app);
    classes()
        .that()
        .areAssignableTo(Repository.class)
        .should()
        .resideInAPackage("dev.homestock.*.adapter.out.persistence.repository")
        .check(app);
  }

  /** Persistence adapters use Spring Data JPA (ADR 5). */
  @Test
  void noClassTalksToTheDatabaseThroughJdbc() {
    noClasses()
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("org.springframework.jdbc..", "java.sql..")
        .check(app);
  }
}
