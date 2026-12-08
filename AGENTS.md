# shift-planner-backend

Backend del Shift Planner: planificación semanal de turnos de empleados por tienda (horarios,
asignaciones, turnos, consolidación semanal y saldo de horas). API REST para el frontend.

## Stack
- Java 25, Spring Boot 4.1.1 (Spring Framework 7, Jackson 3 — paquetes `tools.jackson`)
- Build: Maven (`./mvnw`)
- Starters: `webmvc`, `validation`, `actuator`, `security-oauth2-resource-server`; Lombok (versión gestionada por Boot)
- BD: PostgreSQL 18 + Flyway (migraciones en `src/main/resources/db/migration`), JPA con `ddl-auto: validate`
  y `open-in-view: false`; `docker-compose.yml` en la raíz
- Identidad: Keycloak (imagen fijada en `docker-compose.yml`, puerto 8180, realm `keycloak/realm-shift-planner.json`)
- Tests: JUnit 5, Spring Boot test slices, ArchUnit, Testcontainers 2.x (`postgres:18`, Keycloak)

## Comandos
| Acción | Comando |
|---|---|
| Compilar | `./mvnw -q compile` |
| Tests unitarios y de slice | `./mvnw test` (sin Docker) |
| Suite completa | `./mvnw verify` (requiere Docker: ejecuta los `*IT` con failsafe) |
| Levantar BD y Keycloak | `docker compose up -d` (`spring-boot:run` también los levanta) |
| Arrancar en local | `./mvnw spring-boot:run` (perfil `dev` por defecto) |
| Comprobar que ha levantado | `curl http://localhost:8080/actuator/health` |
| Formatear / lint | TODO — no configurado |

## Estructura
Arquitectura hexagonal (puertos y adaptadores), paquetes por contexto de negocio:

```
com.frcalderon.shiftplanner
├── shared/{domain, infrastructure/{config, adapter/in/rest}}
└── <context>/                           # store, employee, schedule, planning, balance, user...
    ├── domain/                          # modelo de dominio — Java puro
    │   ├── exception/                   # excepciones de dominio
    │   └── repository/                  # puertos de repositorio (interfaces)
    ├── application/
    │   ├── mapper/                      # mappers MapStruct del dominio usados por los casos de uso
    │   └── usecase/                     # un caso de uso = una clase concreta *UseCase (@Service + @Transactional)
    └── infrastructure/
        ├── adapter/in/rest/             # controllers (implementan la interfaz generada), mappers, error handler
        ├── adapter/out/jpa/             # entidades JPA, repos Spring Data, adaptadores de repositorio
        └── config/                      # wiring de beans del contexto
```

- Dependencias: `infrastructure → application → domain`. El dominio no depende de Spring, JPA
  ni Lombok. Los adaptadores de entrada no usan los de salida. Sin ciclos entre contextos.
- Estas reglas las hace cumplir `ArchitectureTest` (ArchUnit); si falla, corrige el diseño,
  no la regla.
- `shared` contiene solo lo transversal (VOs comunes, configuración, manejo global de errores).
  También aloja el código REST generado de la spec OpenAPI (`shared/.../adapter/in/rest/v<n>/{api,model}`).

## Convenciones propias
- Casos de uso: clase concreta por caso (`CreateStoreUseCase`...) con un único método público de nombre semántico
  (`create`, `get`, `list`, `update`, `delete`) y parámetros directos, sin interfaz `port/in` ni records de comando.
  La precondición `If-Match` viaja como `long version`, que Spring convierte desde la cabecera.
- Mappers con MapStruct (`@Mapper(componentModel = "spring", unmappedTargetPolicy = ERROR)`), interfaces en
  `adapter/in/rest` y `adapter/out/jpa`, inyectadas como beans. Los avisos de propiedades sin mapear son error.
- Todos los UUID generados son v7: en entidades `@GeneratedValue` + `@UuidGenerator(style = VERSION_7)`. El dominio no
  genera ids (`id == null` hasta persistir) y usa `UUID` directamente.
- Validaciones del dominio en el constructor compacto del record (`Store`): solo comprobaciones simples
  (`null`/`isBlank`, y sin `\0`, que PostgreSQL rechaza con un 500), sin normalizar ni recortar; lanzan
  `InvalidStoreException` con campo y `code` (`Blank`, `InvalidCharacter`).
- Auditoría: `shared/domain/Audit` (createdAt/By, updatedAt/By y `version`) viaja en el modelo de dominio (null hasta
  persistir). Las entidades usan Spring Data JPA Auditing (`@EntityListeners(AuditingEntityListener.class)`,
  `@CreatedDate/@CreatedBy/@LastModifiedDate/@LastModifiedBy`); `shared/infrastructure/config` aporta
  `@EnableJpaAuditing` y el `AuditorAware` (username del token; `"system"` sin usuario). Columnas `created_at/by`,
  `updated_at/by` `not null`.
- Listados: el puerto recibe `page`/`size` y devuelve `shared/domain/PageResult`. El orden lo fija el adaptador JPA
  con una `Specification` (`JpaSpecificationExecutor`), p. ej. tiendas: `name, id`.
- Los adaptadores JPA solo traducen: sin reglas de negocio ni comprobaciones de existencia.
- `record` para DTOs, consultas y value objects. Lombok solo en infraestructura
  (p. ej. entidades JPA).
- Las entidades JPA no salen de `adapter/out/jpa`: se mapean a modelo de dominio.
- API First: la spec OpenAPI es la fuente de verdad, una por versión en
  `src/main/resources/static/openapi/v<n>/`. `openapi-generator-maven-plugin` genera en
  `target/generated-sources/openapi` las interfaces `*Api` y los modelos (clases, no records) en
  `com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v<n>.{api,model}`. Los controllers
  implementan la interfaz generada sin anotaciones de mapeo propias; nunca se edita lo generado, se
  cambia la spec.
- Versionado por ruta vía `servers` de la spec (`/api/v1`); un cambio incompatible requiere `v2`.
- Errores: todo es `application/problem+json`. `GlobalExceptionHandler` (`shared`, `@Order(LOWEST_PRECEDENCE)`) es el
  catch-all (500 genérico, sin filtrar detalles, con log) y cubre lo transversal (405, 415, ruta inexistente...).
  Cada contexto tiene un `@RestControllerAdvice(assignableTypes = XController.class)` que extiende
  `ApiExceptionHandler` y lleva `@Order(ApiExceptionHandler.CONTEXT_ORDER)` (obligatorio; lo exige `ArchitectureTest`).
  `ApiExceptionHandler` ya traduce las bases de `shared/domain/exception`: `ResourceNotFoundException` → 404,
  `BusinessRuleViolationException` (`code` UPPER_SNAKE_CASE + propiedades extra) → 409 y `DomainValidationException`
  → 400 con `errors: [{field, code, message}]`; las excepciones de contexto extienden esas bases y el handler del
  contexto solo añade lo específico. `FieldError.code` es estable —nombre de la constraint o del invariante— y
  `message` es solo legible, siempre en inglés. Para 401/403: `AuthenticationEntryPoint` y
  `AccessDeniedHandler` escriben este mismo formato, y el global tiene handlers explícitos de
  `AuthenticationException` (401) y `AccessDeniedException` (403); sin ellos el catch-all los convertiría en 500.
- Usa las bases de excepción compartidas, no `@ResponseStatus` (detrás del catch-all acabaría en 500). Los valores de
  las propiedades extra de `BusinessRuleViolationException` deben ser escalares, UUID o listas de ellos (nunca
  nulos ni objetos de dominio).
- Las reglas de negocio de los datos (p. ej. nombre no en blanco) viven en el
  dominio (`InvalidStoreException` con campo + `code`), no en `pattern` de la spec; la spec solo lleva
  límites de longitud/obligatoriedad.
- Concurrencia optimista en PUT y DELETE: columna `version bigint` + `@Version`; la versión vive en `Audit` y la
  respuesta la expone como `version`. PUT/DELETE exigen `If-Match` con ese número (entero `int64` ≥ 0; ausente o
  vacío → 428, no numérico o negativo → 400). No hay cabeceras `ETag` ni `Location`. El caso de uso carga la entidad (404),
  construye el dominio con la versión del cliente mediante el mapper MapStruct de `application/mapper` (`toUpdated`/
  `toDeleted`, conserva la auditoría cargada; aquí salen los 400 de dominio) y lo guarda o borra sin
  comparar versiones: `@Version` lo decide (`merge` compara la versión y `UPDATE/DELETE ... where id and version`
  cubre las carreras). Una versión obsoleta lanza `OptimisticLockingFailureException`, que el handler del contexto
  traduce a 412. Patrón a copiar en los demás recursos editables.
- Contexto `schedule` (horarios de tienda): depende de `store` solo a través de `GetStoreUseCase` (comprueba que la
  tienda existe); `store` no conoce `schedule`. Las tablas de `schedule` referencian `stores(id)` con
  `on delete cascade`, así que borrar una tienda borra sus horarios sin acoplar contextos (los ITs limpian con
  `truncate table stores cascade`). Los horarios se reemplazan completos (7 días) con upsert nativo ordenado, sin
  `If-Match` (gana el último). Horas `HH:mm` ↔ `LocalTime` en el mapper REST, rejilla de 15 min y `opensAt < closesAt` en
  el dominio (`DayHours`).
  Otros contextos que necesiten el horario de una tienda en una semana (p. ej. validar turnos) usan
  `schedule/application/service/StoreScheduleResolver` (`resolve(storeId, IsoWeek)` → override si existe, si no el
  defecto; no comprueba que la tienda exista), nunca los repositorios de `schedule`.
- Contexto `planning` (asignaciones semanales; turnos y horas llegan en #14/#18): depende de `store` y `employee` solo a
  través de `GetStoreUseCase`/`GetEmployeeUseCase` (y `ListEmployeesByIdUseCase` para resolver nombres en lote); ellos no
  conocen `planning`. `weekly_assignments` referencia `stores`/`employees` con `on delete no action` (no `restrict`: con
  RESTRICT PostgreSQL da `23001` y Hibernate no extrae el nombre de la constraint): los adaptadores JPA de store y employee
  traducen la violación de `fk_weekly_assignments_store`/`_employee` a `StoreHasAssignmentsException` /
  `EmployeeHasAssignmentsException` (409), así que los ITs que limpian `employees` usan `truncate ... cascade`. La
  asignación se edita con `PUT /assignments/{id}` + `If-Match` (solo `contractedHours`), el listado semanal no se pagina y
  una semana ISO inválida da 400 antes de consultar tienda o empleado. Los adaptadores JPA detectan violaciones de constraint
  por nombre con `shared/infrastructure/adapter/out/jpa/ConstraintViolations.isViolationOf`.
  Los turnos (`Shift`) cuelgan de la asignación con `on delete cascade`; las reglas que dependan de otros datos (solape, horario de
  tienda, semana bloqueada) van en `planning/application/rule/ShiftRules`, invocado por `CreateShiftUseCase` y `UpdateShiftUseCase`.
  El 409 `SHIFT_OVERLAP` lleva, junto a `conflictingShiftId`, `conflictingDayOfWeek` (ISO), `conflictingStartTime`/`conflictingEndTime`
  (`HH:mm`) y `conflictingStoreHidden` (siempre presente) y, solo si es `false`, `conflictingStoreId`/`conflictingStoreName`. `ShiftRules`
  resuelve la tienda del turno en conflicto por su asignación y pregunta antes a `StoreAccessGuard.canAccess` (no lanza): si el usuario (un
  MANAGER sin esa tienda) no puede verla, no llama a `GetStoreUseCase` (daría 403), omite id y nombre y pone `conflictingStoreHidden: true`.
  ADMIN y llamadas internas siempre reciben la tienda. Nunca se envían nulos.
  Las horas planificadas se calculan solo con `planning/domain/PlannedHours` (`of` y `byAssignment`, minutos en `long` → `BigDecimal` de 2
  decimales); las vistas por lote (#19/#21) cargan los turnos con `ShiftRepository.findByAssignmentIds` (una consulta) y agrupan con
  `PlannedHours.byAssignment`, nunca una consulta por asignación.
  `planning/application/usecase/GetWeekPlanUseCase` (`get(storeId, IsoWeek)` → `WeekPlanEntry`: asignación, nombre, turnos y
  `AssignmentHours`, orden nombre/id, 3 consultas fijas, sin comprobar la tienda) es la entrada de lote para vistas y cierre de semana.
- Contexto `week` (hoja del grafo: depende de `store`, `schedule`, `planning` y `employee` (solo `ListEmployeesByIdUseCase`), nadie depende de él; vista semanal #19, cierre #21 y
  bloqueo #22): `GET /stores/{storeId}/weeks/{year}/{week}` (`GetWeekOverviewUseCase`, `readOnly` + `REPEATABLE_READ` para una lectura
  consistente) devuelve el horario efectivo actual (no congelado), asignaciones con turnos/horas, `daysWorked`/`daysOff` (= 7 − días
  trabajados, sin descontar días de tienda cerrada) y totales por día (siempre 7) y de semana, calculados en el dominio puro
  `week/domain/WeekOverview` desde minutos. `closed`/`closedAt`/`closedBy` salen de `WeekClosure`.
  Cierre (#21, irreversible): `POST /stores/{storeId}/weeks/{year}/{week}/close` → 201 `{storeId, year, week, closedAt, closedBy, movements}`
  (`CloseWeekUseCase`, una transacción; solo ADMIN). Orden: tienda 404 → `WEEK_NOT_ENDED` 409 (el domingo de la semana debe
  haber pasado en `app.timezone`; el `Clock` es un bean, los tests lo fijan) → `WeekClosureRepository.lockExclusive` (`pg_advisory_xact_lock`
  con clave `hashtextextended('week:<store>:<año>:<semana>')`, definida solo en `WeekLocks`, que también aloja el lock compartido de #22)
  → `WEEK_ALREADY_CLOSED` 409 → plan por lote → un `WEEK_CLOSURE` por asignación con `plannedHours − contractedHours ≠ 0` (positivo = la empresa
  debe horas; sin turnos cuenta 0.00 planificadas) → `week_closures` → `WeekClosedEvent` (incluye a quienes cuadran, con `movementId` nulo; los
  listeners deben ser `@TransactionalEventListener(AFTER_COMMIT)`). Defensas: unique `uq_week_closures_store_week` (traducida a 409) e índice
  único parcial de movimientos `WEEK_CLOSURE` por (empleado, tienda, año, semana). `week_closures.store_id` es `on delete cascade`.
  Bloqueo de semanas cerradas (#22): toda mutación de datos de una semana de tienda llama a `shared/domain/WeekLockGuard.ensureOpen(storeId, IsoWeek)`
  antes de escribir y dentro de la transacción de la escritura (implementado en `week`, `MANDATORY`: toma el advisory lock compartido con la clave de
  `WeekLocks` y lanza `WeekClosedException` → 409 `WEEK_CLOSED`). Lo hacen `ShiftRules.check` (alta/edición de turno, primero de las reglas), `DeleteShiftUseCase`,
  `Create/Update/DeleteAssignmentUseCase` y `Replace/DeleteWeekScheduleUseCase`; orden de errores 400 → 404 → `WEEK_CLOSED` → reglas de turno → 412. `default-hours`
  no se bloquea; `ScheduleChangeGuard` (#17) usa `WeekLockGuard.closedWeeks` para ignorar semanas cerradas al buscar conflictos. `closedWeeks` carga las clausuras de los años pedidos y filtra en memoria: válido para semanas actuales y futuras, evitar rangos de años amplios.
  Publicación (#71): `POST /stores/{storeId}/weeks/{year}/{week}/publish` → 201 `{storeId, year, week, publishedAt, publishedBy, notifiedEmployeeIds}`
  (`PublishWeekUseCase`, ADMIN y MANAGER con scoping vía `GetStoreUseCase`). Guarda en `week_publications` solo la **última** publicación por tienda/semana
  y su foto por empleado en `week_publication_employees` (horas contratadas y turnos en forma canónica ordenada, solo la codifica `PublishedShiftsCodec`);
  republicar reemplaza la foto. Orden: 400 → tienda 404/403 → `lockExclusive` (mismo advisory lock que el cierre; las ediciones toman el compartido, así que la foto
  es el último estado confirmado y dos publicaciones se serializan) → `WEEK_CLOSED` → `WEEK_ALREADY_ENDED` (`IsoWeek.hasEndedBy(hoy)`, también lo usa el cierre; el
  propio domingo se puede publicar) → plan por lote → `WEEK_WITHOUT_ASSIGNMENTS` solo si la semana nunca se publicó (si ya se publicó y se vació, se puede
  republicar para avisar a los que salieron). `PublicationDiff` (dominio puro) compara el plan con la foto: `NEW`/`UPDATED`/`REMOVED` se avisan, `UNCHANGED` no
  (sin cambios: 201 con `notifiedEmployeeIds: []`, sin evento; las horas se comparan por valor y los ids de turno no cuentan). `WeekPublishedEvent` (en la transacción,
  solo con destinatarios) lleva lo publicado (turnos y `AssignmentHours`, `Kind` `SCHEDULE`/`NO_SHIFTS` y `firstTime` por destinatario: `NEW`); sus listeners deben ser `AFTER_COMMIT`.
  `publishedAt` sale del `Clock` y `publishedBy` de `CurrentUserProvider` (`"system"` sin usuario). `week_publications` cascada con tienda y empleado.
  Vista semanal y publicación (#71): `GetWeekOverviewUseCase` lee la última publicación y `WeekOverview.of` calcula los flags con el mismo `PublicationDiff` (sin
  segunda comparación): `published`, `publishedAt`/`publishedBy` (null sin publicar), `changedSincePublication` de semana (algún `NEW`/`UPDATED`/`REMOVED`) y por
  asignación (`NEW`/`UPDATED`), siempre `false` si nunca se publicó, y `removedEmployees [{employeeId, employeeName}]` con los nombres en una sola consulta por lote
  y solo si hay removidos (+1 consulta fija de publicación, +1 opcional).
- Contexto `notification` (hoja del grafo: depende de `week` (solo `WeekClosedEvent`, `WeekPublishedEvent` y `PublishedEmployee/Shift`), `planning`, `employee` y `store`; nadie
  depende de él; #45): al cerrar una semana envía un email en español (texto y HTML, todo el texto en
  `application/service/WeeklyScheduleEmailBuilder`) a cada empleado del evento, también con diferencia 0, con turnos por día,
  contratadas/planificadas/diferencia y saldo actual (leído tras el commit). `WeekClosedNotificationListener` es
  `@Async @TransactionalEventListener(AFTER_COMMIT)`, relee los datos con los casos de uso de `store`/`planning`/`employee`, y
  envía por empleado con 3 intentos en memoria (`RetryTemplate`, 1 s y 4 s); un fallo se aísla, nunca se propaga y solo se
  registra con `employeeId`/`closureId` y el tipo de excepción (sin email ni nombre). Es best effort: si la JVM cae o el SMTP
  falla las 3 veces el email se pierde (sin outbox ni reenvío; los emails en vuelo pueden perderse al apagar la app). Con el SMTP caído el listener tarda hasta
  ~3 × timeouts por empleado en un solo hilo virtual (best effort; un circuit breaker podría venir después). Puerto `notification/domain/EmailSender`; `SmtpEmailSender`
  (`JavaMailSender`, multipart UTF-8, timeouts SMTP de 5 s) si `app.mail.enabled=true`, `NoOpEmailSender` en otro caso (defecto:
  la app arranca sin configuración de mail). Variables: `APP_MAIL_ENABLED`, `APP_MAIL_FROM` (obligatoria si enabled) y
  `SPRING_MAIL_HOST/PORT/USERNAME/PASSWORD`; en producción exigir STARTTLS (`spring.mail.properties.mail.smtp.starttls.enable`).
  `management.health.mail.enabled=false` para que un SMTP caído no ponga la salud en DOWN. En `dev` está activado contra Mailpit
  (`docker-compose.yml`, solo loopback; SMTP 1025, UI `http://localhost:8025`). Tests: `WeekClosureEmailIT` usa GreenMail
  (`greenmail-junit5`, versión fijada en `pom.xml`) y awaitility.
  Publicación (#71): `WeekPublishedNotificationListener` (`@Async @TransactionalEventListener(AFTER_COMMIT)`) envía a cada destinatario del
  `WeekPublishedEvent` lo publicado que lleva el evento (turnos y horas; no relee el plan, porque una semana publicada sigue editable) y solo
  relee tienda y empleados (nombre/email) tras el commit. Dos emails en español, sin saldo ni diferencia, en `WeeklyScheduleEmailBuilder`:
  `buildPublished` (`SCHEDULE`: turnos por día, libres, contratadas/planificadas) y `buildNoShifts` (`NO_SHIFTS`: "no tienes turnos asignados
  esta semana" si `firstTime`, "ya no tienes turnos" si no). El texto depende del destinatario, no de la publicación: `firstTime` (estado `NEW`: primera
  publicación o alta posterior) usa "ya está publicado tu horario" y el asunto `Tu horario de la semana ...`; `UPDATED`/`REMOVED` usan "ha cambiado" /
  "ya no tienes turnos" y `Tu horario actualizado de la semana ...`.
  El bucle de envío con `RetryTemplate` (3 intentos, 1 s y 4 s), el aislamiento por empleado y el log sin PII viven en
  `application/service/EmailDelivery`, que usan ambos listeners. Mismo best effort que el cierre (sin outbox: republicar sin cambios no reenvía).
  Cambios de horario con turnos (#17): `schedule/application/service/ScheduleChangeGuard` rechaza con 409 `SCHEDULE_CONFLICTS_WITH_SHIFTS` (extra `shiftIds`, lista de UUID) que el nuevo horario deje turnos fuera de horas. Default hours: semana ISO actual (`Clock`) y futuras de la tienda, sin override propio y no cerradas; reemplazar override: esa semana contra el nuevo horario; borrar override: esa semana contra el horario por defecto (sin configurar = cerrado). `schedule` lee los turnos por el puerto `ScheduledShiftsQuery` (`schedule/domain/repository`), implementado en `planning/infrastructure/adapter/out/jpa/ScheduledShiftsJpaAdapter` (solo `planning -> schedule`). Orden en override: 404 → `WEEK_CLOSED` → conflicto. Riesgo aceptado: guardar un turno a la vez que se reduce el horario puede escapar a la comprobación (no hay bloqueo cruzado entre `ShiftRules` y el guard); ventana pequeña. `findByStoreFromWeek` carga en una sola consulta todos los turnos futuros de la tienda (aceptado; índice `ix_weekly_assignments_store_week`).
- Seguridad (#27): resource server OAuth2 sin estado (`shared/infrastructure/config/SecurityConfig`, `@EnableMethodSecurity`).
  Todo exige `Authorization: Bearer` salvo `/actuator/health/**` y, solo con `springdoc.swagger-ui.enabled=true`,
  Swagger y `/openapi/**`; cualquier ruta nueva queda protegida por defecto. Los JWT de Keycloak se validan en local
  (firma con JWKS, `iss` = `KEYCLOAK_ISSUER_URI`, `aud` = `shift-planner-api`; `KEYCLOAK_JWK_SET_URI` opcional). Solo
  los realm roles `ADMIN`/`MANAGER` pasan a `ROLE_ADMIN`/`ROLE_MANAGER` (`KeycloakRealmRoleConverter`); el nombre del
  principal es `preferred_username` (fallback `sub`). CORS lo aplica la cadena (`http.cors` con `corsConfigurationSource`
  de `CorsConfig`), no hay `CorsFilter` propio. 401/403 siempre `problem+json` (entry point/handler del filtro +
  handlers de `AuthenticationException`/`AccessDeniedException` en `GlobalExceptionHandler`, incluye
  `AuthorizationDeniedException` de `@PreAuthorize`).
- Usuario actual: los casos de uso no leen `SecurityContextHolder`; inyectan `shared/domain/security/CurrentUserProvider`
  (`current()` → `Optional<CurrentUser(id = sub, username, roles)>`, vacío sin autenticar). El `AuditorAware` usa el
  username (`created_by`/`updated_by`) y `"system"` si no hay usuario (tests de adaptador, procesos internos).
- Roles (#28): cada controller lleva `@AdminOrManager` (`shared/infrastructure/security`, `hasAnyRole('ADMIN','MANAGER')`) a nivel
  de clase, así que un token válido sin ninguno de los dos roles recibe 403 en toda la API; las operaciones solo-ADMIN añaden
  `@AdminOnly` (`hasRole('ADMIN')`) en el método, que prevalece sobre la clase. Matriz: ADMIN-only = crear/editar/borrar tiendas y
  empleados, cerrar semana y crear ajustes de saldo; ADMIN y MANAGER = todo lo demás (lecturas de tiendas, empleados y
  movimientos de saldo; horarios, asignaciones, turnos, horas planificadas y vista de semana, lectura y escritura). La restricción
  de MANAGER a sus tiendas llega en #29 (`StoreAccessGuard`); `/managers` y la asignación de tiendas serán `@AdminOnly`. Endpoint
  nuevo: controller con `@AdminOrManager` en la clase (lo exige `ArchitectureTest`), `@AdminOnly` en el método si es de escritura
  restringida, respuesta `Forbidden` en la spec y, en tests, un caso 403 con `TestJwts.manager()` (si es ADMIN-only) y otro con
  `TestJwts.withoutKnownRoles()`; en ITs `TestTokens.manager()`/`withoutKnownRoles()`. El 403 sale de `ProblemDetailAccessDeniedHandler`
  o de `GlobalExceptionHandler` (`AuthorizationDeniedException`). `@PreAuthorize` se evalúa después del binding y la
  validación: un MANAGER que llame a una operación ADMIN-only con cuerpo inválido o `If-Match` ausente/inválido recibe 400/428
  antes que 403 (aceptado: no cambia nada y solo revela la forma de la petición).
- Managers y tiendas (#29): un MANAGER solo ve y toca las tiendas de `manager_stores` (clave = `sub` de Keycloak); ADMIN y las
  llamadas internas sin usuario no tienen restricción. `store/application/StoreAccessGuard` (`ensureCanAccess(storeId)` -> 403
  `StoreAccessDeniedException`; `restrictedStoreIds()` para listados) es obligatorio en todo caso de uso que lea o escriba datos de
  una tienda, llamándolo directamente (antes de cargar la tienda, así un MANAGER recibe 403 también para ids de tienda inexistentes; en asignaciones y turnos por id se carga primero, así que el orden es 404 y luego 403, aceptado porque los ids son UUIDv7) o a
  través de `GetStoreUseCase`/`GetAssignmentUseCase`, que ya lo llaman. Lo vigila `ArchitectureTest`
  (`storeScopedUseCasesCheckStoreAccess`: todo `*UseCase` de `schedule`, `planning` y `week` depende de uno de los tres). Empleados y
  movimientos de saldo no se restringen. Test de un caso de uso nuevo: mock de `StoreAccessGuard` con `doThrow(new
  StoreAccessDeniedException())` y comprobar que no hay lectura ni escritura; y un caso en `ManagerStoreScopingIT` (propia tienda
  2xx, otra 403). `/managers`, `/managers/{id}/stores` son `@AdminOnly`.
- Directorio de managers (#29): `ManagerDirectory` (puerto) lo implementa `KeycloakManagerDirectory` con la Admin API (cliente
  confidencial `shift-planner-backend`, client_credentials, solo `view-realm`/`view-users`; `spring-boot-starter-security-oauth2-client`
  sin `oauth2Login`). Los managers se listan con el endpoint de usuarios del rol `MANAGER`: solo salen quienes lo tienen asignado directamente (no por grupo ni rol compuesto); la comprobación por usuario sí usa los roles efectivos (`role-mappings/realm/composite`). `AssignManagerStoresUseCase` consulta Keycloak fuera de la transacción y delega la escritura en `ManagerStoresReplacer`; el insert es `on conflict do nothing`. Variables: `KEYCLOAK_ADMIN_BASE_URL` (def. `http://localhost:8180`), `KEYCLOAK_REALM`,
  `KEYCLOAK_TOKEN_URI` (opcional) y `KEYCLOAK_ADMIN_CLIENT_SECRET` (obligatoria fuera de `dev`/`test`). Keycloak caído ->
  `ManagerDirectoryUnavailableException` -> 503 `problem+json` solo en los endpoints que consultan el directorio (`GET /managers` y
  `PUT /managers/{id}/stores`); el resto de la API no depende de Keycloak. En ITs usa `InMemoryManagerDirectory.Config` (`@Import`);
  `ManagerDirectoryKeycloakIT` usa el contenedor real.
- Mensajes de error siempre en inglés, sin depender de `Accept-Language` ni del locale de la JVM
  (`spring.web.locale-resolver: fixed` + `spring.web.locale: en`); el frontend traduce a partir de `code`.
- Persistencia JPA: el puerto expone un único `save`; el adapter mapea el dominio completo (auditoría con `version`)
  a la entidad y hace `saveAndFlush`; `@Version` detecta la versión obsoleta (`OptimisticLockingFailureException`, sin traducir
  en el adapter). `@Version` es `Long`:
  `null` = nunca persistida (Spring Data hace `persist`, INSERT sin SELECT); el mapper solo copia la versión si el
  dominio trae auditoría. Con versión, `merge` comprueba la versión y no resucita filas borradas. El borrado
  (`delete(Store)`) mapea el dominio a entidad y `SimpleJpaRepository.delete` hace `merge` + `DELETE ... where id and version`.
- Swagger UI en `/swagger-ui/index.html`, sirviendo la spec propia (`/openapi/v1/shift-planner-api.yaml`);
  `/v3/api-docs` está desactivado.
- Código autodescriptivo: evita Javadoc y comentarios salvo para explicar un porqué no obvio.
  Sin `package-info.java`; los paquetes se crean con su primera clase.
- Salud de la app vía Actuator (`/actuator/health`, con `liveness`/`readiness`); no crear
  endpoints de health propios. Solo `health` está expuesto.
- Semanas ISO-8601 (`year` = año ISO de la semana, `week` 1–53); `dayOfWeek` ISO (1 = lunes).
  Horas como `"HH:mm"` ↔ `LocalTime`, granularidad de 15 min. Horas decimales `BigDecimal`
  con 2 decimales.
- Issues en GitHub (`frcalderon/shift-planner-backend`); ramas `feature/GH-<n>-<slug>`.

## Flujo de GitHub
Las issues viven en el Project "Shift Planner" (columna `Status`: Backlog → In progress → In review → Done).
El estado se consulta y cambia con `scripts/gh-issue-status.sh <issue> [<estado> [--if <estado-actual>]]`.

1. **Al empezar una issue** ("completa/haz la issue N"): `scripts/gh-issue-status.sh N "In progress" --if Backlog`.
   Si no estaba en Backlog, el script no la toca; avisa al usuario de en qué estado estaba.
2. **Al abrir la PR** (siempre contra `develop`, con `Closes #N` en la descripción):
   `scripts/gh-issue-status.sh N "In review"`.
3. **Al mergear en `develop`**: GitHub solo aplica `Closes #N` en PRs contra la rama por defecto (`main`),
   así que el workflow `.github/workflows/close-issues-on-develop-merge.yml` cierra las issues referenciadas
   (`Closes/Fixes/Resolves #N` en la descripción, o `GH-N` en el nombre de la rama). La automatización
   "Item closed" del Project la mueve a Done. No hay que hacer nada a mano.

## CI y releases
- `ci.yml` (PR a `develop` y `main`): check `Build and unit tests` (`./mvnw -B verify -DskipITs`); en PR a `main`
  también `integration-tests / Integration tests` (reutiliza `integration-tests.yml`).
- IT a mano: `gh workflow run integration-tests.yml --ref <rama>` o desde Actions (solo cuando el workflow ya
  está en `main`, la rama por defecto).
- Rulesets (`scripts/gh-rulesets.sh`, idempotente): `develop` y `main` exigen PR mergeada con merge commit
  (sin squash ni rebase, para que `develop` y `main` compartan historial) y sus checks en verde; sin
  force-push ni borrado. Si cambia el nombre de un job, actualiza el script y vuelve a ejecutarlo.
- `release.yml` (push a `main`): versión con `scripts/release-version.sh` (conventional commits desde el último
  tag `v*`: `!`/`BREAKING CHANGE` → major, `feat` → minor, resto → patch), commit `chore(release): vX.Y.Z` y
  tag en `main`, imagen `ghcr.io/frcalderon/shift-planner-backend:X.Y.Z` (buildpacks), GitHub Release y PR a
  `develop` con `X.Y.(Z+1)-SNAPSHOT` (rama `chore/next-snapshot-X.Y.(Z+1)`). Mergea esa PR antes de la
  siguiente release. Si el workflow falla después del push del tag, re-ejecutarlo no sirve: completa a mano
  los pasos que falten (`gh release create vX.Y.Z --generate-notes`, push de la rama de snapshot y su PR).
- La imagen de GHCR queda enlazada al repo (etiqueta `org.opencontainers.image.source`) y hereda su visibilidad
  pública: se descarga sin credenciales.
- El bot es la GitHub App `frcalderon-release-bot` (variable `RELEASE_APP_CLIENT_ID`, secret
  `RELEASE_APP_PRIVATE_KEY`); es el único bypass del ruleset de `main`. Usa su token y no `GITHUB_TOKEN` para
  lo que deba disparar otros workflows (PRs, releases).

## Tests
- Perfil `test` (`@ActiveProfiles("test")`) en los tests de Spring.
- `@WebMvcTest` está en `org.springframework.boot.webmvc.test.autoconfigure` (Boot 4).
- `ArchitectureTest`: reglas de arquitectura. `archunit.properties` tiene
  `archRule.failOnEmptyShould=false` porque aún hay paquetes vacíos.
- Integración: anota la clase con `@IntegrationTest` (`@SpringBootTest` + perfil `test` +
  `TestcontainersConfiguration`, PostgreSQL con `@ServiceConnection` y Flyway real) y nómbrala `*IT`
  para que la ejecute failsafe en `verify`. Los `*Test` (surefire) no deben necesitar BD.

- Autenticación en tests: la clave de firma de test está en `src/test/resources/security/` (no es secreto; solo vale
  para tests). Los ITs (`@IntegrationTest`) importan `TestTokens` y arrancan con `jwk-set-uri` apuntando a un JWKS local
  (`LocalJwks`), con el mismo decoder, `iss` y `aud` que producción. Con `RestTestClient`:
  `client = client.mutate().defaultHeaders(tokens.asAdmin()).build()` en un `@BeforeEach` (o `.headers(tokens.asManager())`
  por petición); con MockMvc: `.header("Authorization", "Bearer " + tokens.admin())`. `TestTokens` ofrece `admin()`,
  `manager()`, `manager(sub)`, `withRoles(username, sub, roles...)`, `withoutKnownRoles()` y los inválidos `expired()`,
  `wrongAudience()`, `wrongIssuer()`, `signedWithOtherKey()`; `createdBy` de un admin es `TestTokens.ADMIN_USERNAME`.
  Los `*JpaAdapterIT` y los casos de uso invocados sin petición siguen auditando `"system"`.
- Slices `@WebMvcTest`: `@Import({ SecurityConfig.class, ... })` (cadena real con sus reglas) y
  `mvc.get().with(admin())` con `TestJwts.admin()`/`manager()`/`withoutKnownRoles()` (`jwt()` de spring-security-test);
  cada controller incluye un caso sin token → 401 `problem+json`. Sin `addFilters = false`.
- Un IT extremo a extremo con Keycloak real (`KeycloakAuthIT`, `KeycloakTestContainer` con el realm versionado) no usa
  `@IntegrationTest`: apunta `issuer-uri` al contenedor y obtiene tokens con `shift-planner-cli`.

## Notas
- `application.yaml` es un único fichero multi-documento con perfiles `dev` y `test`.
- Hilos virtuales activados (`spring.threads.virtual.enabled=true`): evita `synchronized`
  alrededor de I/O.
- Los avisos de Mockito/byte-buddy sobre agentes dinámicos en JDK 25 son ruido inofensivo.
- `.agents/` se versiona y solo contiene documentos de feature (`.agents/features/<slug>.md`).
  No guardes ahí ficheros temporales ni locales.
