package dev.homestock.bff;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

/**
 * The BFF without a database: sessions stay in memory. SessionStoreIntegrationTest covers the
 * session store in Postgres.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
    properties = {
      "spring.autoconfigure.exclude="
          + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
          + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration,"
          + "org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration",
      "homestock.bff-client-secret=test-secret",
    })
@AutoConfigureMockMvc
@interface BffTest {
  String ISSUER = "http://localhost:8081/realms/homestock";
}
