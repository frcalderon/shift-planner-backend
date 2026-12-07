# shift-planner

Backend for planning employee shifts across stores. Built with Java 25 and Spring Boot 4.

## Running locally

Requirements: Java 25 and Docker (for the PostgreSQL database).

```bash
docker compose up -d     # start PostgreSQL
./mvnw spring-boot:run   # start the app on http://localhost:8080
./mvnw test              # run the tests
```

`./mvnw spring-boot:run` also starts the `docker-compose.yml` services automatically (and leaves them running
when the app stops), so the explicit `docker compose up -d` is optional.

Check that it is up:

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP","components":{"db":{"status":"UP"},...}}
```

`/actuator/health` (with the liveness and readiness probes) is the only exposed Actuator endpoint. It reports
the `db` component (database connectivity) without details.

### Profiles

- `dev`: default profile, with debug logging for `com.frcalderon.shiftplanner`.
- `test`: used by the tests (`@ActiveProfiles("test")`), with quieter logging.

Configuration lives in a single multi-document file: `src/main/resources/application.yaml`.

### Database

PostgreSQL 18, started with `docker compose up -d` (see `docker-compose.yml`). The app connects with the
following settings, all overridable through environment variables:

| Variable | Default |
|---|---|
| `DB_HOST` | `localhost` |
| `DB_PORT` | `5432` |
| `DB_NAME` | `shiftplanner` |
| `DB_USERNAME` | `shiftplanner` |
| `DB_PASSWORD` | `shiftplanner` |

The compose service itself reads `POSTGRES_DB`, `POSTGRES_USER` and `POSTGRES_PASSWORD` (same defaults).

Schema changes are Flyway migrations in `src/main/resources/db/migration` (`V<n>__<description>.sql`), applied
automatically at startup. Hibernate runs with `ddl-auto=validate`: it never changes the schema, it only checks
that the entities match it.

## API

API First: the OpenAPI spec (`src/main/resources/static/openapi/v1/shift-planner-api.yaml`) is the source of
truth. The build generates the controller interfaces and models from it into `target/generated-sources/openapi`.
The API is versioned by path (`/api/v1`).

- Swagger UI: http://localhost:8080/swagger-ui/index.html (serves the spec above; `/v3/api-docs` is disabled).
- Stores: `GET/POST /api/v1/stores` (paginated list with `page` and `size`), `GET/PUT/DELETE /api/v1/stores/{id}`.
- Errors are `application/problem+json`; validation errors include `errors: [{field, code, message}]`
  (`code` is stable, `message` is human-readable).
- Updates and deletes use optimistic concurrency: every store response carries its `version`, and
  `PUT`/`DELETE` require `If-Match` with that number (`428` if missing, `400` if it is not a non-negative integer,
  `412` if it does not match the current version). There are no `ETag` or `Location` headers.
- Store ids are UUID v7, assigned by Hibernate when the store is persisted.
- Error messages are always in English, regardless of `Accept-Language`; use `code` for client logic.

## Architecture

Hexagonal architecture, organized by bounded context. Each context has its own
`domain`, `application` and `infrastructure` packages; `shared` holds what is common to all of them.

```
com.frcalderon.shiftplanner
├── ShiftPlannerApplication
├── shared/
│   ├── domain/
│   └── infrastructure/
│       ├── config/
│       └── adapter/in/rest/
└── <context>/                           # store, employee, schedule, shift, balance, user...
    ├── domain/                          # model, domain exceptions, repository ports — plain Java
    │   └── repository/
    ├── application/
    │   ├── mapper/                      # MapStruct mappers that build domain objects for the use cases
    │   └── usecase/                     # use cases: one concrete *UseCase class each
    └── infrastructure/
        ├── adapter/in/rest/             # controllers, mappers, error handler
        ├── adapter/out/jpa/             # JPA entities, Spring Data repos, repository adapters
        └── config/                      # bean wiring
```

### Dependency rule

Dependencies point inwards: `infrastructure → application → domain`.

- `domain` is plain Java: no Spring, JPA or Lombok.
- `domain` defines the repository ports (`domain/repository`); `application` depends only on `domain` and holds the
  use cases (`usecase/`, concrete classes with direct parameters). `@Transactional` lives in the use cases.
- `infrastructure` implements the repository ports and wires everything with Spring.
- Lombok is used only in `infrastructure`.
- Use records for DTOs, queries and value objects. Web and JPA mappers are generated with MapStruct.
- Entities are audited (`created_at/by`, `updated_at/by`) with Spring Data JPA Auditing; listings are
  ordered by the JPA adapter with a `Specification` (stores: `name, id`).

These rules are enforced by `ArchitectureTest` (ArchUnit), which runs with the regular tests.
