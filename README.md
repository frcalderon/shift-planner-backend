# shift-planner

Backend for planning employee shifts across stores. Built with Java 25 and Spring Boot 4.

## Running locally

Requirements: Java 25 and Docker (for PostgreSQL and Keycloak).

```bash
docker compose up -d     # start PostgreSQL and Keycloak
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

## Authentication (Keycloak)

Identities live in [Keycloak](https://www.keycloak.org/) (self-hosted OIDC); the backend stores no users or
passwords. Locally, `docker compose up -d` (or `./mvnw spring-boot:run`) starts Keycloak on
http://localhost:8180 with the realm `shift-planner` imported from `keycloak/realm-shift-planner.json`
(`start-dev`, embedded database, no volume: recreating the container re-imports the realm). The image is pinned in
`docker-compose.yml`, which is also where the integration tests read it from.

Dev-only credentials (they live in the versioned realm file):

| What | Value |
|---|---|
| Keycloak console (`master` realm) | `admin` / `admin` |
| User with role `ADMIN` | `admin` / `admin` |
| User with role `MANAGER` | `manager` / `manager` |
| Client `shift-planner-web` | public, Authorization Code + PKCE (S256), redirect `http://localhost:5173/*` |
| Client `shift-planner-cli` | public, direct access grants (`curl`, Swagger, tests) |
| Client `shift-planner-backend` | confidential, service account, secret `dev-backend-secret` |

Access tokens carry `iss`, `aud` = `shift-planner-api` and `realm_access.roles`. Get one with:

```bash
curl -s http://localhost:8180/realms/shift-planner/protocol/openid-connect/token \
  -d client_id=shift-planner-cli -d grant_type=password -d username=admin -d password=admin
```

The service account of `shift-planner-backend` is read-only: client roles `view-users` and `query-users` of
`realm-management`, plus `view-realm` (Keycloak requires it to list the users of a realm role). It is used by the
backend to list managers; its secret is a deployment secret (`KEYCLOAK_ADMIN_CLIENT_SECRET`).

### Production setup

Do not import the dev realm file in production: it contains dev users, known passwords, a public client with direct
access grants (`shift-planner-cli`) and a fixed client secret. Set the realm up in Keycloak instead:

1. Create the realm `shift-planner` and the realm roles `ADMIN` and `MANAGER` (exactly these names, upper case: the backend ignores any other spelling).
2. Create a client scope `shift-planner-api` with an *Audience* mapper (included custom audience
   `shift-planner-api`, add to access token) and make it a default scope of the clients below.
3. Create the public client `shift-planner-web`: standard flow only, PKCE method `S256`, the real redirect URIs,
   web origins and post-logout redirect URIs of the frontend.
4. Create a client scope `kc-admin-api` (type Default, include in token scope) with a mapper of type *Admin API
   audience* (`oidc-admin-api-audience-mapper`, add to access token). Without it Keycloak rejects the Admin API
   calls of the backend with 401, because the token lacks the audience `<keycloak-url>/admin/realms/shift-planner`.
5. Create the confidential client `shift-planner-backend`: service accounts only (no standard or direct grant), a
   generated secret, default scopes `roles` (required: it puts the `realm-management` roles in the token) and
   `kc-admin-api`, and assign its service account the `realm-management` roles `view-users`, `query-users` and
   `view-realm` (nothing else).
6. Create the first user, set a real password and assign the realm role `ADMIN`. Managers are users with the
   realm role `MANAGER`. Do not create `shift-planner-cli`, `admin` or `manager` dev users.
7. Keep access token lifespans short (5-15 minutes); disabling a user takes effect when its token expires.

### Protecting the API

The backend is an OAuth2 resource server: every endpoint requires `Authorization: Bearer <access token>` issued by
Keycloak, except `/actuator/health/**` and, only when Swagger UI is enabled (`dev`/`test`), Swagger UI and the spec
(`/openapi/**`). Tokens are validated locally (signature with the cached JWKS, expiry, `iss` and `aud`
`shift-planner-api`); there is no call to Keycloak per request, and the app starts even if Keycloak is down.
Missing, malformed, expired, wrongly signed, wrong-issuer or wrong-audience tokens get `401` `problem+json`.
Only the realm roles `ADMIN` and `MANAGER` (exact, case-sensitive names: `admin` is ignored) become authorities (`ROLE_ADMIN`, `ROLE_MANAGER`); the role matrix is
enforced in a later change. `createdBy`/`updatedBy` hold the token's `preferred_username` (`system` when there is
no authenticated user).

| Variable | Default | Meaning |
|---|---|---|
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8180/realms/shift-planner` | Expected `iss`; also used for discovery |
| `KEYCLOAK_JWK_SET_URI` | empty | Fetch keys from here instead of discovery (internal URL when the public issuer is not reachable from the backend); `iss` is still checked against `KEYCLOAK_ISSUER_URI` |

Manager endpoints (ADMIN only): `GET /api/v1/managers` lists the Keycloak users with the `MANAGER` role (read from Keycloak on every call; only users with the role assigned directly are listed, not those getting it through a group or a composite role), `GET`/`PUT /api/v1/managers/{managerId}/stores` read/replace the stores a manager can work with (`managerId` is the Keycloak
user id, the `sub` of their tokens). A MANAGER only sees and edits data of their assigned stores (403 on any other; no stores means an
empty store list). If Keycloak cannot be reached these two endpoints answer `503`; the rest of the API is unaffected.

| Variable | Default | Meaning |
|---|---|---|
| `KEYCLOAK_ADMIN_BASE_URL` | `http://localhost:8180` | Keycloak base URL used for the Admin API |
| `KEYCLOAK_REALM` | `shift-planner` | Realm to read managers from |
| `KEYCLOAK_TOKEN_URI` | derived from the two above | Token endpoint override |
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | `dev-backend-secret` in `dev`/`test`, required otherwise | Secret of the `shift-planner-backend` service account |

If Keycloak (or the JWKS) cannot be reached when a token has to be validated, the request fails with `500` and no detail (the keys are cached after the first successful fetch). Requests without a token still get `401` and health stays public.

Using the API by hand: get a token as above and send `-H "Authorization: Bearer $TOKEN"`; in Swagger UI press
*Authorize* and paste the token. The frontend must use Authorization Code + PKCE against `shift-planner-web` and
send the access token; browser CORS preflights (`OPTIONS`) need no token.

## API

API First: the OpenAPI spec (`src/main/resources/static/openapi/v1/shift-planner-api.yaml`) is the source of
truth. The build generates the controller interfaces and models from it into `target/generated-sources/openapi`.
The API is versioned by path (`/api/v1`).

- Swagger UI: http://localhost:8080/swagger-ui/index.html (serves the spec above; `/v3/api-docs` is disabled).
- Stores: `GET/POST /api/v1/stores` (paginated list with `page` and `size`), `GET/PUT/DELETE /api/v1/stores/{id}`.
- Employees: `GET/POST /api/v1/employees` (same pagination, ordered by `name`), `GET/PUT/DELETE /api/v1/employees/{id}`.
  `email` is unique ignoring letter case (`409` with `code` `EMPLOYEE_EMAIL_TAKEN`); `defaultContractedHours` is
  required, from 0 to 168 with at most 2 decimals, and is returned with 2 decimals.
- Errors are `application/problem+json`; see [Errors](#errors).
- Updates and deletes use optimistic concurrency: every store and employee response carries its `version`, and
  `PUT`/`DELETE` require `If-Match` with that number (`428` if missing, `400` if it is not a non-negative integer,
  `412` if it does not match the current version). There are no `ETag` or `Location` headers.
- Store ids are UUID v7, assigned by Hibernate when the store is persisted.
- Error messages are always in English, regardless of `Accept-Language`; use `code` for client logic.

## Errors

Error responses are `application/problem+json` (RFC 9457; a `406` may fall back to another type when the client's `Accept` excludes it) with `type` (`about:blank`), `title`, `status`,
`detail` and `instance`. Messages are in English regardless of `Accept-Language`, and bodies never include stack
traces or internal exception details (unexpected errors are logged on the server); the `detail` of 404 and 409 is a
client-facing domain message.

| Status | When |
|---|---|
| 400 | Invalid body, parameter or header; malformed JSON. Includes `errors` for validation failures |
| 404 | Resource not found, or no such route |
| 405 | Method not supported for the route (with an `Allow` header) |
| 406 | The `Accept` header cannot be satisfied |
| 409 | A business rule was violated. Includes `code` |
| 412 / 428 | `If-Match` version mismatch / missing (see Stores and Employees) |
| 415 | `Content-Type` not supported |
| 500 | Unexpected error; `detail` is always `An unexpected error occurred.` |

Two kinds of stable codes, which are different things:
- `errors: [{field, code, message}]` (400): `code` is the violated constraint or invariant (`NotNull`, `Size`, `Blank`...).
- `code` at the root (409): UPPER_SNAKE_CASE business rule (`SHIFT_OVERLAP`, `WEEK_CLOSED`...). A rule may add
  extension members at the root, such as `conflictingShiftIds`.

```json
{"type":"about:blank","title":"Bad Request","status":400,"detail":"Invalid request content.",
 "instance":"/api/v1/stores","errors":[{"field":"name","code":"Blank","message":"name must not be blank"}]}
```
```json
{"type":"about:blank","title":"Conflict","status":409,"detail":"The shift overlaps another shift of the employee",
 "instance":"/api/v1/shifts","code":"SHIFT_OVERLAP","conflictingShiftIds":["0198f2c4-7b1e-7c3a-9d52-4e8a1f6b3c70"]}
```
```json
{"type":"about:blank","title":"Internal Server Error","status":500,"detail":"An unexpected error occurred.",
 "instance":"/api/v1/stores"}
```

`401` and `403` produced by the security filter chain use the same format (`401` carries `WWW-Authenticate: Bearer`). Other errors raised outside Spring MVC (servlet filters) are not covered and still go through Boot's `/error`.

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
