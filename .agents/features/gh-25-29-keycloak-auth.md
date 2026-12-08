---
slug: gh-25-29-keycloak-auth
state: closed          # draft | planned | implementing | checking | ready | closed | needs-decision
size: L                 # S | M | L
risk: high              # low | medium | high
plan_approved: yes      # aprobado por el orquestador por delegación del usuario
base: ef55c620a71af005aa855cd0ee74a8297dba9b7e
candidate: 4e977afb79761e9f # hash del candidato congelado (candidate.sh)
tests: pass  # pending | pass | fail
review: approved-with-notes  # pending | approved | approved-with-notes | changes-requested
corrections: 1          # máximo 1 (por fase)
---

# GH-25…29 — Autenticación con Keycloak, roles y scoping por tienda

## Objetivo
Proteger la API con identidades gestionadas por **Keycloak** (OIDC autoalojado): el backend es un resource server
OAuth2 puro que valida los JWT de Keycloak, mapea los realm roles `ADMIN`/`MANAGER` a autoridades, aplica la matriz de
roles de #28 y limita a cada manager a sus tiendas asignadas (#29). Sin login, contraseñas ni refresh tokens en el
backend: el frontend usa Authorization Code + PKCE contra Keycloak, que gestiona refresh, reset y MFA. Solo ADMIN y
MANAGER tienen cuenta; los empleados no (por ahora).

Una fase = una issue = una rama `feature/GH-<n>-<slug>` y una PR contra `develop`, mergeadas en orden:
**#25 → #27 → #28 → #29**. #26 se cierra.

## Decisiones vinculantes del usuario (2026-12-07)
- IdP = Keycloak; backend = resource server (`issuer-uri` / `jwk-set-uri`); roles desde claim del token (realm roles
  `ADMIN`, `MANAGER`). Sin endpoint de login, sin contraseñas, sin refresh tokens en el backend.
- Solo ADMIN y MANAGER tienen cuenta; los empleados no.
- Matriz de roles = la confirmada en el comentario de #28. #29: manager sin tiendas → lista vacía / 403; endpoint
  mínimo solo-ADMIN para asignar tiendas a un manager.
- #27 se publica como `feat` normal (no `!`).
- #29: ADMIN elige managers de una lista: el backend consulta la Keycloak Admin API con un cliente confidencial de
  solo lectura (`shift-planner-backend`, service account con `view-users`/`query-users`, secreto por env, incluido en
  el realm de dev) y expone `GET /api/v1/managers` (solo ADMIN); la asignación de tiendas usa ese id (`sub`).
- #26 cerrada como *not planned* (la cierra el orquestador con el comentario propuesto).
- Sustituye al plan anterior `gh-25-27-authentication.md` (usuarios propios + JWT HS256), descartado.

## Contexto
- `origin/develop` 06ee239: contextos `store` y `employee` (V3 `employees`); schedules (V4/V5) en vuelo. Lo demás de la
  matriz (horarios, asignaciones, turnos, overview, cierre de semana, saldos: #10–#24) **aún no existe**: #28/#29
  aplican la matriz a lo existente y dejan regla + mecanismo para que cada issue futura aplique su fila.
- Sin Spring Security en `pom.xml`. Boot 4.1.1 gestiona `spring-boot-starter-security-oauth2-resource-server` y
  `spring-boot-starter-security-oauth2-resource-server-test` (BOM 4.1.1; el nombre heredado
  `spring-boot-starter-oauth2-resource-server` sigue gestionado). Security 7.1.x. Jars no descargados aún: el
  implementer verifica firmas y propiedades contra los jars.
- `docker-compose.yml`: solo `postgres:18`; `spring-boot-docker-compose` (`lifecycle-management: start-only` en
  `dev`) lo arranca con `spring-boot:run`.
- CORS: `shared/infrastructure/config/CorsConfig.java` (`corsConfigurationSource` en `/api/**` + bean `CorsFilter`
  independiente a retirar). `CorsIT` cubre preflight.
- Auditoría: `JpaAuditingConfig` → `AuditorAware` fijo `"system"`; `StoreApiIT`, `StoreJpaAdapterIT` y los ITs de
  employee asertan `"system"`.
- Errores: `GlobalExceptionHandler` (catch-all 500) + `ApiExceptionHandler`; AGENTS ya prevé `AuthenticationEntryPoint`
  / `AccessDeniedHandler` problem+json y handlers explícitos 401/403 en el global.
- `ArchitectureTest`: dominio sin Spring; `application` no depende de `..infrastructure..`; `adapter.in` no usa
  `adapter.out` ni `domain.repository`; sin ciclos entre slices (`shared` es un slice: no puede depender de contextos).
- Swagger UI solo `dev`/`test` (`springdoc.swagger-ui.enabled`); spec propia en `/openapi/v1/shift-planner-api.yaml`.

## Criterios de aceptación (globales)
- [ ] `docker compose up` / `./mvnw spring-boot:run` levantan Keycloak con el realm versionado; los usuarios dev
      `admin` / `manager` obtienen tokens; el frontend en `http://localhost:5173` puede hacer login con PKCE.
- [ ] Sin token, token inválido, expirado, de otro emisor o sin la audiencia `shift-planner-api` → 401 problem+json.
      Token válido → pasa. Público: `/actuator/health/**` y, solo con Swagger UI activo, Swagger + `/openapi/**`.
- [ ] Rol insuficiente → 403 problem+json (filtro o `@PreAuthorize`), nunca 500.
- [ ] `createdBy/updatedBy` = `preferred_username` del token; `"system"` sin autenticación.
- [ ] Matriz de #28 aplicada a stores y employees y documentada en AGENTS para las issues siguientes.
- [ ] Manager: solo ve sus tiendas (lista filtrada, vacía si no tiene), 403 en las demás; ADMIN asigna tiendas.
- [ ] ITs rápidos con tokens firmados localmente; unos pocos ITs extremo a extremo con Keycloak real.

## Decisiones
| Decisión | Elegido | Alternativa | Por qué |
|---|---|---|---|
| Versión de Keycloak | Imagen oficial `quay.io/keycloak/keycloak:<26.x.y>` fijada a parche exacto (el implementer elige la última estable al implementar); una sola fuente: compose + propiedad `keycloak.image` en tests (leída de `src/test/resources`) | `latest` / tag menor flotante | Reproducible; el realm export depende del formato de la versión |
| Keycloak en dev | Servicio `keycloak` en `docker-compose.yml`: `start-dev --import-realm`, puerto `8180` (8080 es el backend), BD embebida dev-file (sin volumen), `KC_BOOTSTRAP_ADMIN_USERNAME/PASSWORD` dev, `KC_HEALTH_ENABLED=true` + healthcheck (sin curl en la imagen: `bash` con `/dev/tcp` sobre 9000) | Keycloak sobre el mismo PostgreSQL | Mínimo y desechable; reimporta el realm al recrear el contenedor |
| Realm versionado | `keycloak/realm-shift-planner.json` (montado en `/opt/keycloak/data/import`): realm `shift-planner`; realm roles `ADMIN`, `MANAGER`; client scope `shift-planner-api` con *audience mapper* (`aud: shift-planner-api`) como default scope de los clientes; cliente público **`shift-planner-web`** (standard flow, PKCE S256 obligatorio, sin implicit ni direct grants, redirect `http://localhost:5173/*`, web origins `http://localhost:5173`, post-logout redirect igual); cliente público **`shift-planner-cli`** solo dev/test (solo direct access grants) para `curl`, Swagger y los ITs E2E; usuarios dev `admin`/`admin` (ADMIN) y `manager`/`manager` (MANAGER) con contraseña no temporal | Sin cliente CLI (tokens solo por navegador) | El cliente CLI hace usable `curl`/Swagger y permite ITs E2E sin navegador; el fichero es solo de dev, prod no lo importa |
| Cliente confidencial / Admin API | Cliente confidencial **`shift-planner-backend`** en el realm: solo `serviceAccountsEnabled` (sin standard/direct flow), service account con roles de cliente `realm-management` `view-users` y `query-users` (y nada más; si algún endpoint exige otro rol de lectura se añade el mínimo, verificado en IT); secreto ← `KEYCLOAK_ADMIN_CLIENT_SECRET`, valor fijo de dev en el realm import | Admin user/contraseña de Keycloak; rol `realm-admin` | Decisión del usuario; privilegio mínimo de solo lectura |
| Producción | Sin bootstrap en el backend. Se documenta en README cómo crear realm, roles, clientes, audience mapper y el primer ADMIN en Keycloak, y las variables del backend | Bootstrap desde el backend | El backend no gestiona identidades |
| Config del resource server | Propiedades de Boot: `spring.security.oauth2.resourceserver.jwt.issuer-uri` ← `KEYCLOAK_ISSUER_URI` (dev: `http://localhost:8180/realms/shift-planner`), `jwk-set-uri` ← `KEYCLOAK_JWK_SET_URI` opcional (red interna cuando el issuer público no es alcanzable desde el pod), `audiences: shift-planner-api`. Decoder lazy (la app arranca aunque Keycloak no esté) | `JwtDecoder` propio | Código mínimo; Boot añade validadores de `iss`, `aud` y tiempos |
| Audiencia | Validada (`aud` debe contener `shift-planner-api`) | Sin validar `aud` | Evita aceptar tokens del mismo realm emitidos para otros clientes |
| Roles → autoridades | `KeycloakRealmRoleConverter` (shared): `realm_access.roles` → solo `ADMIN`/`MANAGER` → `ROLE_ADMIN`/`ROLE_MANAGER` (ignora `default-roles-*`, `offline_access`...), dentro de un `JwtAuthenticationConverter` | Mapper de Keycloak que aplane a un claim `roles` + propiedades `authorities-claim-name` / `authority-prefix` | Funciona con el token estándar de Keycloak sin configuración extra del realm en prod |
| Nombre del principal | `setPrincipalClaimName("preferred_username")` (fallback `sub` si falta) | `sub` | `getName()` legible para auditoría; la identidad estable (`sub`) se usa en #29 |
| `AuditorAware` | Autenticación no anónima → `getName()` (`preferred_username`); si no, `"system"` | `sub` en `created_by` | Legible en auditoría; snapshot aceptable aunque el username cambie |
| Usuario actual en aplicación | `shared/domain/security/{CurrentUser(String id, String username, Set<Role> roles), Role, CurrentUserProvider}` (Java puro) + impl `shared/infrastructure/security/SecurityContextCurrentUserProvider` | Que los casos de uso lean `SecurityContextHolder` | Casos de uso testeables sin Spring Security; lo usan #29 y futuros `closedBy` |
| CSRF / sesión / CORS | CSRF off, `STATELESS`, sin `httpBasic`/`formLogin`; `http.cors(withDefaults())` con el `corsConfigurationSource` existente y se **elimina** el bean `CorsFilter` | Mantener el filtro aparte | API bearer sin cookies; un único punto de CORS; preflight sin token |
| Rutas públicas | `/actuator/health`, `/actuator/health/**`; con `springdoc.swagger-ui.enabled=true` además `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**`, `/openapi/**`; `DispatcherType.ERROR` permitido; resto `authenticated()` | Spec siempre pública | No expone la superficie en prod (`ApiDocumentationDisabledIT` se adapta: spec 401 sin token) |
| 401/403 | `ProblemDetailAuthenticationEntryPoint` (delegando en `BearerTokenAuthenticationEntryPoint` para `WWW-Authenticate`, cuerpo genérico sin detalles del fallo) y `ProblemDetailAccessDeniedHandler` en `shared/infrastructure/adapter/in/rest`, con el `JsonMapper` de Jackson 3; registrados en `exceptionHandling` y en `oauth2ResourceServer` | Respuestas vacías por defecto | Formato único problem+json |
| Global handler | `GlobalExceptionHandler`: `AuthenticationException` → 401, `AccessDeniedException` (incluye `AuthorizationDeniedException`) → 403 | Catch-all → 500 | Exigido por AGENTS; protege `@PreAuthorize` |
| Method security | `@EnableMethodSecurity` en #27; reglas en #28 | Activarlo en #28 | #28 solo añade anotaciones |
| Aplicación de la matriz (#28) | `@PreAuthorize` en los métodos del controller (implementan la interfaz generada): lecturas `isAuthenticated()` por defecto de la cadena, escrituras ADMIN-only `hasRole('ADMIN')`; una constante/meta-anotación `@AdminOnly` en shared | Request matchers por ruta en `SecurityConfig` | Regla junto al endpoint, sin duplicar rutas de la spec; cada issue futura anota su controller |
| Scoping por tienda (#29) | Tabla `manager_stores(manager_id varchar(255), store_id uuid references stores on delete cascade, created_at, created_by, primary key(manager_id, store_id))` en el contexto `store`; `manager_id` = `sub` de Keycloak. Los casos de uso consultan `CurrentUserProvider`: `ListStoresUseCase` filtra por tiendas asignadas si es MANAGER (vacía si ninguna); `GetStoreUseCase` → 403 si no asignada. Componente reutilizable `StoreAccessGuard` (store/application) para los contextos con recursos por tienda | `@PreAuthorize("@storeAccess...")` en SpEL | El filtrado de listados no se puede hacer con anotaciones; lógica en aplicación testeable con unitarios |
| Tipo de `manager_id` | `varchar(255)` con value object `ManagerId(String)` | `uuid` | Keycloak usa UUID para usuarios locales, pero los federados (LDAP) tienen ids no UUID |
| 403 desde aplicación | Nueva base `shared/domain/exception/AccessDeniedDomainException` (nombre final a elegir) → 403 en `ApiExceptionHandler` | Lanzar `AccessDeniedException` de Spring en casos de uso | Coherente con las bases de excepción existentes; dominio sin Spring |
| Cómo refiere ADMIN a un manager | `GET /api/v1/managers` (ADMIN) lista los usuarios de Keycloak con realm role `MANAGER` (`id` = `sub`, `username`, `firstName`, `lastName`, `email`); `PUT /api/v1/managers/{managerId}/stores` `{storeIds}` (reemplaza el conjunto, idempotente) y `GET` del mismo recurso, ambos ADMIN. El `PUT` comprueba en el directorio que el id existe y tiene rol `MANAGER` (si no → 404) y que las tiendas existen (si no → 404 con los ids) | Pegar el `sub` sin validar; directorio alimentado al iniciar sesión | Decisión del usuario (lista desde Keycloak) |
| Puerto del directorio | Contexto `store` (dueño de `manager_stores` y del scoping): `store/domain/Manager` (record `ManagerId id, username, firstName, lastName, email`) y puerto `store/domain/repository/ManagerDirectory` (`List<Manager> findAll()`, `Optional<Manager> findById(ManagerId)`); casos de uso `ListManagersUseCase`, `AssignManagerStoresUseCase`, `GetManagerStoresUseCase` | Contexto `manager` nuevo | Evita dependencias cruzadas: scoping, asignaciones y directorio viven juntos; nada depende de vuelta |
| Adaptador Keycloak | `store/infrastructure/adapter/out/keycloak/{KeycloakManagerDirectory, KeycloakUserRepresentation, KeycloakAdminProperties}`: `RestClient` con `OAuth2ClientHttpRequestInterceptor` + `AuthorizedClientServiceOAuth2AuthorizedClientManager` (registro `keycloak-admin`, `client_credentials`; Spring Security cachea el token y lo renueva al expirar). Llamadas: `GET /admin/realms/{realm}/roles/MANAGER/users?briefRepresentation=true&first=&max=` paginando hasta agotar (orden por `username` en el adapter) y `GET /admin/realms/{realm}/users/{id}` + `.../role-mappings/realm` para `findById`. Timeouts: conexión 2 s, lectura 5 s. Sin caché de usuarios | Caché propia del token; `keycloak-admin-client` | Token caching estándar sin código propio ni dependencia pesada; solo usuarios con el rol asignado directamente (no vía grupos/composite: documentado) |
| Dependencia OAuth2 client | `spring-boot-starter-security-oauth2-client` (nombre Boot 4) en #29; registro en `spring.security.oauth2.client.registration.keycloak-admin` (`client-id`, `client-secret` ← env, `authorization-grant-type: client_credentials`) + `provider.keycloak-admin.token-uri` ← `KEYCLOAK_TOKEN_URI`; `app.keycloak.admin.{base-url, realm}` ← `KEYCLOAK_ADMIN_BASE_URL`, `KEYCLOAK_REALM`. Comprobar que la autoconfig del client no añade `oauth2Login` (hay `SecurityFilterChain` propia) | `RestClient` manual con token a mano | Lo estándar de Spring Security 7 |
| Keycloak no disponible | Fallo de conexión, timeout o 5xx/401 del token → `ManagerDirectoryUnavailableException` que extiende una nueva base `shared/domain/exception/ExternalServiceUnavailableException` → **503** problem+json (`detail` genérico "The identity provider is temporarily unavailable.", log WARN con causa, sin cabecera `Retry-After`) desde `ApiExceptionHandler`. Solo afecta a `GET /managers` y al `PUT` de asignación; el scoping y el resto de la API no consultan Keycloak (validación JWT con JWKS cacheado) | 502; degradar a lista vacía | 503 indica indisponibilidad temporal sin culpar al cliente; una lista vacía ocultaría el fallo |
| Listado de managers | Array sin paginar ordenado por `username` | `page/size` + `PageResult` | Pocos managers y Keycloak no da total; excepción documentada a la convención de listados |
| Manager borrado en Keycloak | Sus filas de `manager_stores` quedan huérfanas e inofensivas (no puede obtener token); `GET /managers/{id}/stores` sigue respondiendo | Limpiar con job/evento | Sin acoplarse a eventos de Keycloak; limpieza fuera de alcance |
| Directorio en tests | Unitarios: fake `InMemoryManagerDirectory` (test sources). Slices: casos de uso con `@MockitoBean`. ITs bulk: `@TestConfiguration` con el fake como `@Primary` (importable, no en todos los ITs) para no depender de Keycloak. Adaptador real: `KeycloakManagerDirectoryIT` con el contenedor Keycloak y el realm versionado (lista `manager` y no `admin`; `findById`; Keycloak inalcanzable → excepción de indisponibilidad) y un IT de API → 503 apuntando a un puerto cerrado | `WireMock` | El realm real prueba permisos mínimos del service account |
| Tokens en ITs (bulk) | Par RSA de test versionado en `src/test/resources/security/` (no es secreto); perfil `test` con `jwt.public-key-location` + mismos `issuer-uri`/`audiences` (o, si Boot no combina validadores con clave pública, un `JwtDecoder` de test con los mismos validadores); bean `TestTokens` (importado por `@IntegrationTest`) firma RS256 tokens con forma Keycloak (`iss`, `aud`, `sub` UUID, `preferred_username`, `realm_access.roles`, `exp`): `admin()`, `manager(sub)`, `expired()`, `wrongAudience()`, `asAdmin()` → `Consumer<HttpHeaders>` | Keycloak Testcontainers en todos los ITs | Sin contenedor extra ni latencia; cubre el mismo converter y validadores |
| ITs extremo a extremo | `KeycloakAuthIT` (1–2 clases) con `GenericContainer` de la imagen fijada importando **el mismo** realm JSON; token real vía `shift-planner-cli` (password grant) para `admin` y `manager` → 200/403, y validación de `aud`/`iss` reales | Módulo `com.github.dasniko:testcontainers-keycloak` | Sin dependencia extra ni riesgo de compatibilidad con Testcontainers 2.x; prueba que el realm versionado sirve |
| Slices `@WebMvcTest` | `@Import(SecurityConfig.class)` (`public`, importa `CorsConfig`, converter, entry point y handler) + `.with(jwt().authorities(...))` de `spring-security-test`; un caso sin token → 401 por controller; en #28 casos 403 por rol | `addFilters = false` | Los slices prueban la cadena real y las reglas de método |
| Swagger UI | Esquema `bearerAuth` (http/bearer/JWT) en la spec, `security` global; el token se obtiene con el cliente CLI | Flujo `oauth2` authorizationCode en la spec | La spec estática no puede llevar URLs de Keycloak por entorno |
| Caducidad / revocación | Vida del access token la fija Keycloak (default 5 min; documentar 5–15 min); deshabilitar a un usuario surte efecto al expirar | Introspección | Resource server stateless sin llamadas por petición |
| Migraciones | Solo #29 (`manager_stores`): **V6** (V4/V5 reservadas a schedules en vuelo), renumerar al rebasar | — | Aditiva |
| Release de #27 | `feat(security): ...` normal | `feat!` | Decisión del usuario |

## Propuesta de issues
Pie común (igual que las existentes):

> ---
> _Conventions: Java 25 (LTS) + Spring Boot 4.1 (Spring Framework 7, Spring Security 7, Hibernate 7, Jackson 3 — `tools.jackson` packages), PostgreSQL 18, Flyway. DTOs are Java `record`s. Weeks are ISO-8601 (`year` = ISO week-based year, `week` 1–53). `dayOfWeek` is ISO (1 = Monday … 7 = Sunday). Times travel as `"HH:mm"` and are stored as `LocalTime`; shifts use 15-minute granularity (same as the frontend). Hours are decimals with 2 places (`BigDecimal`)._

### #25 — retitular: "Run Keycloak locally with a versioned realm"
```markdown
## Context
Authentication is delegated to Keycloak (self-hosted OIDC). The backend only validates tokens (#27); it stores no users or passwords.

## Scope
- `keycloak` service in `docker-compose.yml` (pinned image version, port 8180, `start-dev --import-realm`, healthcheck) so `./mvnw spring-boot:run` brings it up.
- Versioned realm export `keycloak/realm-shift-planner.json`: realm `shift-planner`, realm roles `ADMIN` and `MANAGER`, client scope adding audience `shift-planner-api`, public SPA client `shift-planner-web` (Authorization Code + PKCE S256, redirect/web origins `http://localhost:5173`), dev-only public client `shift-planner-cli` (direct access grants, for curl/Swagger/tests), read-only confidential client `shift-planner-backend` (service account only, `realm-management` roles `view-users` and `query-users`, dev secret) used by the backend in #29, dev users `admin` (ADMIN) and `manager` (MANAGER).
- README: dev credentials, how to get a token with curl, and how to set up the realm, clients (including the read-only service account and its secret) and the first ADMIN in production.

## Acceptance criteria
- [ ] Integration test starts the pinned Keycloak image with the same realm file and obtains tokens for `admin` and `manager` containing `aud: shift-planner-api` and the expected `realm_access.roles`.
- [ ] The `shift-planner-backend` service account can obtain a token (client credentials) and list users with role MANAGER, and nothing beyond read access.
- [ ] No backend login endpoint, passwords or refresh tokens.

## Out of scope
Protecting the API (#27). Employees have no accounts.
```

### #26 — cerrar como *not planned*
Comentario propuesto: "Superseded by the Keycloak decision: login, refresh tokens and password handling live in Keycloak
(Authorization Code + PKCE from the frontend). See #25 and #27." Título sin cambios.

### #27 — retitular: "Protect API endpoints with Keycloak-issued JWTs"
```markdown
## Scope
- Stateless `SecurityFilterChain` with `oauth2ResourceServer(jwt)` (Spring Security 7 lambda DSL) configured from `issuer-uri` (optional `jwk-set-uri`) and audience `shift-planner-api`; no hand-written JWT filter.
- `JwtAuthenticationConverter` maps Keycloak `realm_access.roles` (`ADMIN`, `MANAGER`) to `ROLE_*` authorities; principal name = `preferred_username`.
- Public: `/actuator/health/**`; Swagger UI and `/openapi/**` only when Swagger UI is enabled. Everything else requires a valid token.
- 401/403 responses as `application/problem+json` (entry point, access denied handler, and `GlobalExceptionHandler` handling `AuthenticationException`/`AccessDeniedException`, including `AuthorizationDeniedException`). Method security enabled.
- `AuditorAware` returns the authenticated username (`"system"` when unauthenticated); a `CurrentUser` abstraction for use cases.
- CORS through `http.cors` with the existing configuration; remove the standalone `CorsFilter`.
- OpenAPI spec documents the bearer scheme.
- No calls to Keycloak per request: tokens are validated locally with the cached JWKS.

## Acceptance criteria
- [ ] No token / invalid / expired / wrong issuer / wrong audience → 401 problem+json.
- [ ] Valid token → request goes through; `createdBy`/`updatedBy` hold the username.
- [ ] Existing integration and slice tests updated to authenticate through a reusable test helper (locally signed tokens); at least one end-to-end test with a real Keycloak token.

## Depends on
#25, #6, #5
```

### #28 — mantener título, cuerpo actualizado
```markdown
## Scope
- Enforce the confirmed role matrix (see comment below) with method security (`@PreAuthorize`) on controllers, for the endpoints that exist today (stores, employees): writes are ADMIN-only, reads allowed to both roles.
- Document the matrix in `AGENTS.md` so each later endpoint (#10–#24, and the manager endpoints of #29) applies its row (e.g. close week, balance adjustments and manager/store assignment ADMIN-only).
- Forbidden → 403 `ProblemDetail`.

## Acceptance criteria
- [ ] Integration tests per role for every existing endpoint group (MANAGER gets 403 on store/employee writes, 2xx on reads).
- [ ] Slice tests cover 403 for MANAGER on write operations.

## Depends on
#27
```

### #29 — mantener título, cuerpo actualizado
```markdown
## Scope
- ADMIN-only `GET /api/v1/managers`: users with realm role `MANAGER`, read from the Keycloak Admin API (`id` = Keycloak user id/`sub`, `username`, `firstName`, `lastName`, `email`), through an outbound port with a Keycloak adapter (`RestClient`, client-credentials token of the read-only `shift-planner-backend` service account, cached by Spring Security).
- `manager_stores` table (migration) linking a manager id to stores.
- ADMIN-only `PUT /api/v1/managers/{managerId}/stores` (replaces the set of store ids; 404 if the id is not a MANAGER in Keycloak or a store does not exist) and `GET /api/v1/managers/{managerId}/stores`.
- Keycloak unavailable → 503 `ProblemDetail` on the manager endpoints only; the rest of the API does not depend on it.
- MANAGER: store list filtered to assigned stores (empty if none); any other store → 403. A reusable store-access check for store-scoped contexts (schedules, assignments, shifts, overview) as they are implemented.

## Acceptance criteria
- [ ] Integration tests: manager of store A lists only A and gets 403 on store B; a manager without stores gets an empty list; MANAGER cannot call the assignment endpoints.
- [ ] Deleting a store removes its assignments.
- [ ] Integration test against a real Keycloak container lists the dev `manager` (not `admin`); unreachable Keycloak → 503.
- [ ] The Keycloak client is read-only and its secret comes from the environment.

## Out of scope
Creating, editing or deleting Keycloak users from the backend.

## Depends on
#28
```

## Plan

### Fase 1 — #25 Keycloak local con realm versionado (`feature/GH-25-keycloak-dev`)
- Riesgo: low
- Ficheros previstos: `docker-compose.yml` (servicio `keycloak`), `keycloak/realm-shift-planner.json`,
  `src/test/resources/keycloak.properties` (o similar) con la imagen fijada, `pom.xml` (solo si hace falta algo de test;
  `GenericContainer` ya está en Testcontainers), `KeycloakRealmIT`, `README.md`, `AGENTS.md` (stack: Keycloak, puerto,
  comandos).
- Tests que la demuestran: `KeycloakRealmIT` (contenedor con el realm → password grant con `shift-planner-cli` para
  `admin`/`manager`; decodificar el payload: `iss`, `aud` contiene `shift-planner-api`, `realm_access.roles`,
  `preferred_username`; el cliente `shift-planner-web` no admite direct grant; el service account de
  `shift-planner-backend` obtiene token por client credentials, lista usuarios con rol `MANAGER` y recibe 403 en una
  operación de escritura de la Admin API).
- [x] Servicio compose con healthcheck y versión fijada
- [x] Realm export (roles, scope de audiencia, clientes web/cli/backend de solo lectura, usuarios dev)
- [x] IT del realm y documentación (dev + producción)
- Criterio de hecho: `./mvnw spring-boot:run` levanta Postgres y Keycloak; `curl` obtiene un token; `./mvnw verify`
  verde; PR `Closes #25`.

### Fase 2 — #27 Proteger la API (`feature/GH-27-protect-api`)
- Riesgo: high
- Ficheros previstos: `pom.xml` (starters resource server + test); `application.yaml` (`issuer-uri`, `jwk-set-uri`,
  `audiences`; perfil `test` con clave pública local); `shared/infrastructure/config/SecurityConfig.java` (public,
  `@EnableMethodSecurity`), `KeycloakRealmRoleConverter`; `shared/infrastructure/adapter/in/rest/{ProblemDetailAuthenticationEntryPoint, ProblemDetailAccessDeniedHandler}`;
  `GlobalExceptionHandler` (401/403); `CorsConfig` (sin `CorsFilter`); `JpaAuditingConfig` (`AuditorAware`);
  `shared/domain/security/*` + `shared/infrastructure/security/SecurityContextCurrentUserProvider`; spec (`bearerAuth`,
  `security`, respuesta `Unauthorized` en operaciones); test: `security/test-jwt-{private,public}.pem`, `TestTokens`,
  `IntegrationTest` (`@Import`), ITs de store/employee/errores/CORS/docs, slices (`@Import` + `jwt()`),
  `KeycloakAuthIT`; `AGENTS.md` (cómo autenticar ITs y slices, auditoría, rutas públicas) y `README.md`.
- Tests que la demuestran:
  - `KeycloakRealmRoleConverterTest` (roles conocidos → `ROLE_*`, ignora otros, sin claim → vacío; principal
    `preferred_username`/fallback `sub`)
  - `SecurityIT` (sin token / malformado / firma ajena / expirado / `iss` o `aud` erróneos → 401 problem+json con
    `WWW-Authenticate: Bearer`; válido → 200; health público; ruta inexistente: con token 404, sin token 401)
  - `CorsIT` (preflight sin token 200/403; GET sin token desde origen permitido → 401 con cabeceras CORS)
  - `ApiDocumentationIT` / `ApiDocumentationDisabledIT` (público solo con UI activa)
  - `StoreApiIT`, employee ITs con token; `createdBy` = username del token; `*JpaAdapterIT` siguen en `"system"`
  - `JpaAuditingConfigTest`, `SecurityContextCurrentUserProviderTest`
  - `GlobalExceptionHandlerTest` (`AuthorizationDeniedException` → 403, `AuthenticationException` → 401)
  - `StoreControllerTest`, `EmployeeControllerTest` con `jwt()` + caso sin token → 401
  - `KeycloakAuthIT` (token real de Keycloak → 200 en un endpoint protegido)
- [x] Dependencias y config del resource server (issuer, jwk, audiencia)
- [x] Cadena, converter, rutas públicas, CORS integrado
- [x] 401/403 problem+json y handlers globales; method security activo
- [x] `AuditorAware` + `CurrentUserProvider`
- [x] Spec con bearer
- [x] `TestTokens`, ITs/slices actualizados, IT E2E
- Criterio de hecho: ningún endpoint de negocio accesible sin token, 401/403 siempre problem+json, suite verde, PR
  `Closes #27` con commit `feat(security): ...`.

### Fase 3 — #28 Matriz de roles (`feature/GH-28-role-based-access`)
- Riesgo: medium
- Ficheros previstos: `StoreController`, `EmployeeController` (`@PreAuthorize` en create/update/delete), anotación
  `shared/infrastructure/security/AdminOnly` (o constante SpEL), spec (respuesta `Forbidden` 403 en esas operaciones),
  `AGENTS.md` (matriz completa y cómo aplicarla en endpoints nuevos), tests.
- Tests que la demuestran: slices con `jwt()` MANAGER → 403 en escrituras y 2xx en lecturas; `RoleAccessIT` por
  grupo de endpoints con `TestTokens.admin()`/`manager()`; token sin roles conocidos → 403 en escrituras.
- [x] Anotaciones en controllers existentes
- [x] 403 documentado en la spec
- [x] Matriz en AGENTS
- [x] Tests por rol
- Criterio de hecho: MANAGER no puede escribir stores/employees; suite verde; PR `Closes #28`.

### Fase 4 — #29 Managers limitados a sus tiendas (`feature/GH-29-manager-store-scoping`)
- Riesgo: high (autorización por datos)
- Ficheros previstos: `pom.xml` (`spring-boot-starter-security-oauth2-client`); `application.yaml` (registro
  `keycloak-admin`, `app.keycloak.admin.*`, env vars); `V6__create_manager_stores_table.sql` (renumerar al rebasar);
  `store/domain/{ManagerId, Manager, ManagerStores}`, `store/domain/repository/{ManagerStoreRepository, ManagerDirectory}`,
  `store/domain/exception/ManagerDirectoryUnavailableException`,
  `shared/domain/exception/{AccessDeniedDomainException, ExternalServiceUnavailableException}` (+ 403 y 503 en
  `ApiExceptionHandler`); `store/application/usecase/{ListManagersUseCase, AssignManagerStoresUseCase, GetManagerStoresUseCase}`,
  `store/infrastructure/adapter/out/keycloak/*`, `store/infrastructure/config` (RestClient + authorized client manager),
  `store/application/StoreAccessGuard`; cambios en `ListStoresUseCase`, `GetStoreUseCase` (y el puerto de listado
  filtrado por ids); `store/infrastructure/adapter/out/jpa/*ManagerStore*`; `store/infrastructure/adapter/in/rest/ManagerStoreController`
  (+ handler); spec (`/managers`, `/managers/{managerId}/stores`, tag `Managers`, respuesta 503); tests; `AGENTS.md`
  (cómo usar `StoreAccessGuard`, variables de Keycloak Admin) y `README.md`.
- Tests que la demuestran: unitarios de `StoreAccessGuard`, `ListStoresUseCase` (ADMIN todo, MANAGER filtrado, vacío),
  `GetStoreUseCase` (403), `AssignManagerStoresUseCase` (reemplazo, tiendas inexistentes, manager inexistente o sin rol
  → 404, directorio caído → excepción), `ListManagersUseCase` (con fake); `KeycloakManagerDirectoryIT` (contenedor real:
  lista `manager` y no `admin`, `findById`, paginación, inalcanzable → indisponible); `ManagerApiIT` (fake del
  directorio: listado ADMIN 200, MANAGER 403; Keycloak inalcanzable → 503 problem+json); `ManagerStoreJpaAdapterIT`
  (PK, cascade al borrar tienda); `ManagerStoreScopingIT` (manager A ve solo A, 403 en B, sin tiendas → lista vacía,
  MANAGER → 403 en endpoints de asignación); slice del controller nuevo.
- [x] Migración y persistencia
- [x] Puerto `ManagerDirectory` + adaptador Keycloak (client credentials, timeouts, 503)
- [x] Endpoints ADMIN de listado y asignación
- [x] Filtrado/403 en casos de uso de store y guard reutilizable
- [x] Tests y docs
- Criterio de hecho: los criterios de #29 en verde; PR `Closes #29`.

## Riesgos transversales
- **Seguridad** (alto): validar `iss` **y** `aud`; no confiar en roles fuera de `ADMIN`/`MANAGER`; scoping por datos en
  #29 (un olvido en un contexto futuro filtra datos → regla en AGENTS + `StoreAccessGuard` + tests por contexto);
  cliente CLI con direct grants solo en el realm de dev (nunca en prod; documentado); credenciales dev en el repo
  solo para dev; la clave privada de test está en `src/test` y solo vale para tests.
- **Contrato de API** (alto en #27): todo exige `Authorization: Bearer`; el frontend debe integrar Keycloak (PKCE)
  antes de desplegar #27. #28 añade 403 en escrituras para MANAGER; #29 cambia los listados para MANAGER.
- **Despliegue**: el `iss` del token es la URL pública de Keycloak; si el backend no la alcanza, usar
  `KEYCLOAK_JWK_SET_URI` interno. Keycloak de prod (alojamiento, BD, backups) queda fuera; solo se documenta.
- **Migración de BD** (medio, #29): V6 con V4/V5 en vuelo; renumerar al rebasar; BD dev con orden distinto → recrear
  o `flyway repair`. Aditiva.
- **Ramas en vuelo** (schedules y siguientes): tras #27 necesitan `TestTokens` en ITs y `@Import(SecurityConfig.class)`
  + `jwt()` en slices; tras #28/#29 aplicar su fila de la matriz y `StoreAccessGuard`.
- **Dependencia de Keycloak en runtime** (#29): solo `GET /managers` y la asignación; caída → 503. El secreto del
  service account es un secreto nuevo de despliegue (`KEYCLOAK_ADMIN_CLIENT_SECRET`); el de dev va en el realm import.
  Si el service account recibe más roles de los necesarios, el backend podría leer más de lo debido: el IT lo fija.
- **Rendimiento**: validación JWT local con JWKS cacheado; Keycloak E2E solo en 1–2 ITs (≈10–20 s extra en `verify`).
- **Compatibilidad**: `createdBy` pasa de `"system"` al username; spec deja de ser pública con la UI apagada.

## Pendientes para el usuario
Ninguno. Resueltos el 2026-12-07: listado de managers vía Admin API (#29) y #26 cerrada como *not planned*.

## Recibo de revisión
<Lo rellena receipt-review por fase: base, candidato, riesgo, veredicto, hallazgos, corrección.>

## Registro
- 2026-12-07 — Plan inicial (usuarios propios + JWT HS256, #25–#27) creado y descartado por cambio de dirección.
- 2026-12-07 — Replanificado con Keycloak para #25–#29 sobre `origin/develop` 06ee239; estado `planned`, pendiente de
  aprobación del usuario.
- 2026-12-07 — Plan aprobado: aprobado por el orquestador por delegación del usuario; decisiones del usuario
  2026-12-07: Keycloak, solo ADMIN/MANAGER, matriz original, listado de managers vía Admin API, #26 cerrada.
  Actualizados decisiones, fase #29 y cuerpos de #25/#27/#28/#29.
- 2026-12-07 — Fase 1 (#25) implementada en `feature/GH-25-keycloak-dev`: Keycloak 26.8.2, realm versionado, `KeycloakRealmIT` (6 tests); `./mvnw verify` verde (294 tests). Sin commit.
- 2026-12-07 — Fase 1: corrección acotada del review (README kc-admin-api/roles, timeout y raíz del proyecto en el contenedor de test, puerto 8180 en 127.0.0.1).

- 2026-12-08 — Fase 4 (#29) implementada en `feature/GH-29-manager-store-scoping` (V11, guard, directorio Keycloak, endpoints `/managers`, ITs con Keycloak real y 503). Sin commit.

- 2026-12-08 — Fase 4: corrección acotada del review (insert idempotente, 400 en storeIds nulos/managerId inválido, id UUID en el adaptador, Keycloak fuera de la transacción, roles efectivos, docs).

## Recibo de revisión — fase 1 (#25)
- Candidato `5e4ab294575cc59b` (base `a5aa508`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes (`view-realm` aceptado: no hay alternativa de menor privilegio sin grupos).
- Corrección única: README con la creación del scope `kc-admin-api`, timeout de arranque de 3 min y raíz del proyecto robusta en el contenedor de test, Keycloak en `127.0.0.1:8180`. Verificada por el orquestador. Candidato final `9cc2748458adc826`.
- Tests: 294 unit + IT en verde (`./mvnw verify`).
- Rebasado sobre develop `ed45e8a`; tests 276 unit + 122 IT (incl. KeycloakRealmIT 6/6).
- 2026-12-07 — Fase 2 (#27) implementada en `feature/GH-27-protect-api`: resource server, converter, 401/403 problem+json, `CurrentUserProvider`, `TestTokens`/`LocalJwks`, `SecurityIT`, `KeycloakAuthIT`; `./mvnw clean verify` verde. Sin commit. Desviaciones: clave de test `test-jwt-signing-key.pem` (no `-private`), JWKS local por `jwk-set-uri` en vez de `public-key-location` (Boot elige el decoder de `issuer-uri` si coexisten), entry point propio (sin `BearerTokenAuthenticationEntryPoint`).
- 2026-12-07 — Fase 2: review #27 (opus, high) approved-with-notes; corrección acotada aplicada (spec `Unauthorized` solo problem+json, roles sensibles a mayúsculas y comportamiento con Keycloak caído documentados, `IdentityProviderUnreachableIT`, `SecurityIT` con `nbf` futuro y HS256 con la clave pública). Rebasada sobre develop be23e35 (planning #13, balance #23/#24, #50): conflictos solo en spec y AGENTS.md (se conservan ambos lados), ITs/slices nuevos autenticados. `./mvnw clean verify` verde (368 unit + 189 IT).

## Recibo de revisión — fase 2 (#27)
- Candidato `c110481b8ace6cce` (base `72e71dd`), revisión opus riesgo high: approved-with-notes, sin bloqueantes (issuer+audience+exp validados en prod, alg none/HS rechazados, sin permitAll accidental, CORS en 401).
- Corrección única: spec `Unauthorized` solo problem+json; roles sensibles a mayúsculas y Keycloak caído (500 sin detalle) documentados; `IdentityProviderUnreachableIT`; `SecurityIT` con `nbf` futuro y HS256.
- Rebasado sobre develop `be23e35` (#13, #23, #24, #50) con ITs/slices nuevos autenticados; candidato final `59a3dd3cb6a8fbf3`; 368 unit + 189 IT.
- 2026-12-08 — Fase 3 (#28) implementada en `feature/GH-28-role-based-access`: `@AdminOrManager` por clase y `@AdminOnly` por método en todos los controllers, `Forbidden` 403 en la spec, regla ArchUnit, `RoleAccessIT` y casos 403 en slices; `./mvnw clean verify` verde (520 unit + 287 IT). Sin commit. Desviación: token válido sin ADMIN/MANAGER → 403 también en lecturas (el plan solo lo fijaba para escrituras).
- 2026-12-08 — Fase 3: review #28 (opus, high) approved-with-notes; corrección acotada: regla ArchUnit exige `@AdminOrManager`/`@AdminOnly` en `@RestController`/`@Controller`, AGENTS documenta 400/428 antes de 403, imports en slices y controllers. `./mvnw clean verify` verde (520 unit + 287 IT).

## Recibo de revisión — fase 3 (#28)
- Candidato `7b8e6596710909be` (base `6a04bfd`), revisión opus riesgo high: approved-with-notes, sin bloqueantes. Matriz verificada operación a operación (30 operaciones: 8 `@AdminOnly`, 22 `@AdminOrManager` por clase; el nivel de método sustituye al de clase); `proxyTargetClass` sin efectos laterales; 403 problem+json sin fuga; token sin rol → 403 en todo (desviación del texto del plan, elegida por seguridad).
- Corrección única: regla ArchUnit estricta (`@RestController`/`@Controller` deben llevar `@AdminOrManager` o `@AdminOnly`); documentado que `@PreAuthorize` corre tras binding/validación (400/428 antes que 403); imports en tests y orden en controllers. Candidato final `4c4cdc4fe7bdd6c0`.
- Tests: 520 unit + 287 IT.

## Recibo de revisión — fase 4 (#29)
- Candidato `bda238b274afca56` (base `ef55c62`), revisión opus riesgo high: approved-with-notes, sin bloqueantes. Aislamiento verificado en todos los casos de uso de store, schedule, planning y week (comprobación antes de leer o escribir; `GetWeekPlanUseCase` comprueba por sí mismo); 403 antes que 404 para tiendas; listado filtrado en la consulta; listener asíncrono sin usuario no bloqueado y sin ruta HTTP sin rol; secreto de Keycloak por entorno, cuenta de servicio de solo lectura, oauth2-client sin `oauth2Login`, 503 genérico.
- Corrección única: PUT idempotente (`on conflict do nothing`); `storeIds` con null y `managerId` inválido → 400; ids no UUID nunca llegan a la Admin API (404); llamadas a Keycloak fuera de la transacción (`ManagerStoresReplacer`); comprobación de rol efectivo (composite) por usuario; limitación del listado (solo rol directo) documentada; redacción de AGENTS.md sobre 404/403 por id; comentario del caso sin usuario en `StoreAccessGuard`. Candidato final `4e977afb79761e9f` (verificado por el orquestador).
- Tests: 866 (550 unit + 316 IT), incl. ITs con Keycloak real.

- 2026-12-08 — Cerrado: todas las issues del documento mergeadas en develop.
