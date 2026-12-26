# 5. Store business data with Spring Data JPA and Hibernate

Status: accepted · 2026-12-23

## Context

The first repositories of the Java app were written as SQL with Spring's `JdbcClient`. Every new table needs the same inserts, updates and row mapping again. The [high-level design](../high-level-design.md) also plans a change history of items and stock with Hibernate Envers, which needs entities. The project owner asked for Spring Data and Hibernate instead of SQL, while there are only three tables to move.

## Decision

Repositories in the Java app use Spring Data JPA with Hibernate.

- Entities and Spring Data interfaces stay in `infrastructure`. The domain keeps its own records and repository interfaces, without JPA types, and a class in `infrastructure` connects the two.
- Flyway owns the schema. Hibernate only checks at startup that the entities match it.
- Queries that do more than a method name can say are written in JPQL, not SQL.
- `@Version` refuses a change based on an old version, and `@Lock` locks a household before its members change.

`ArchitectureTest` checks the first rule and refuses JDBC in the app's code. The BFF is not affected: Spring Session stores its sessions with JDBC.

## Alternatives considered

- **SQL with `JdbcClient`**: every statement is visible, and nothing happens behind it. Rejected because of the repeated mapping code, and because Envers would need entities next to it anyway.
- **Spring Data JDBC**: repositories without mapping code, and simpler than JPA, with no lazy loading or session. Rejected because it does not use Hibernate, so there is no Envers.
- **Entities as the domain model**: one class per table instead of a record and an entity. Rejected because the rules would then depend on JPA, against the [foundation spec](../specs/001-foundation.md).

## Consequences

- A new table needs an entity and an interface, and simple queries need no code.
- Entity history can use Envers as planned.
- There is one more class per table, and code that copies between entity and domain record.
- Hibernate decides when statements run. Code that must learn of a conflict has to flush, as `JpaHouseholdRepository.update` does.
- To show members' names, `households` maps identity's `app_user` table a second time, read only. Look at this again when a second module needs names.
- 2026-12-26: [ADR 6](0006-ports-and-adapters-in-the-java-app.md) replaced the packages and class names used above. The decision for JPA stands.
