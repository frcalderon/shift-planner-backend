---
slug: gh-8-stores-api
state: closed           # draft | planned | implementing | checking | ready | closed | needs-decision
size: L                 # S | M | L
risk: high              # low | medium | high
plan_approved: yes      # yes cuando el usuario aprueba el plan
base: 6ffee255026e1792d6565c3657f2199b91344ade
candidate: 15dab2b5badcdb67 # hash del candidato congelado (candidate.sh)
tests: pass             # pending | pass | fail
review: approved-with-notes # pending | approved | approved-with-notes | changes-requested
corrections: 1          # máximo 1
---

# GH-8 — Entidad Store y API CRUD v1 (API First)

## Objetivo
Primer contexto de negocio real: CRUD de tiendas expuesto en `/api/v1/stores`, diseñado
API First (la especificación OpenAPI es la fuente de verdad y el código del adaptador web se
genera a partir de ella). Sienta los patrones que copiarán el resto de contextos: spec
versionada, generación de código, error handler por contexto y Swagger UI.

## Contexto
- Issue: https://github.com/frcalderon/shift-planner-backend/issues/8 (la issue dice
  `/api/stores`; el usuario pide versionar → `/api/v1/stores`).
- Aún no hay código de negocio: solo `ShiftPlannerApplication`, `ArchitectureTest` (5 reglas
  hexagonales), `@IntegrationTest` + `TestcontainersConfiguration` (PostgreSQL 18 real con Flyway).
- Migraciones: solo `V1__init.sql` (vacía). JPA `ddl-auto: validate`, `open-in-view: false`.
- `application.yaml` multi-documento (perfiles `dev`, `test`); Actuator solo expone `health`.
- #5 (manejo global de errores) sigue abierta → este contexto lleva su propio handler.
- `openapi-generator-maven-plugin` 7.26.0: generador `spring` soporta `useSpringBoot4` y
  `useJackson3` (Jackson 3, `tools.jackson`). Los modelos generados son clases, no records.

## Criterios de aceptación
- [x] Spec OpenAPI 3.x versionada en el repo describe `/api/v1/stores` (GET lista, GET `/{id}`,
      POST, PUT `/{id}`, DELETE `/{id}`), modelos de request/response y errores ProblemDetail.
- [x] El build genera las interfaces/modelos desde la spec; el controller las implementa (no
      hay anotaciones de mapeo escritas a mano).
- [x] Migración Flyway crea la tabla de tiendas: `id`, `name` (obligatorio), `address`,
      `created_at`, `updated_at`.
- [x] Códigos: 201 al crear (sin `Location` desde la fase 9), 200 en lecturas/actualización, 204 al borrar,
      404 si no existe, 400 con entrada inválida (detalle por campo) — cuerpo ProblemDetail.
- [x] Error handler específico del contexto store (no global).
- [x] Borrado de tienda con asignaciones → 409: queda como TODO/FK hasta #13.
- [x] Swagger UI sirve la spec propia (no la generada desde el código).
- [x] Las entidades JPA no salen de persistencia; `ArchitectureTest` en verde.
- [x] Tests de integración (`*IT`) de los endpoints; tests unitarios/slice donde aporten.

## Decisiones
| Decisión | Elegido | Alternativa | Por qué |
|---|---|---|---|
| Diseño de la API | API First: spec OpenAPI → `openapi-generator-maven-plugin` (spring, interfaceOnly) | Code first con springdoc | Decisión del usuario |
| Versionado | Prefijo de ruta `/api/v1` | Cabecera / media type | Decisión del usuario |
| Errores | `@RestControllerAdvice` específico del contexto store con ProblemDetail; el genérico llegará después | Handler global ahora (#5) | Decisión del usuario: un handler por contexto + uno genérico más adelante |
| Documentación | Swagger UI sirviendo la spec propia | Solo fichero en repo / spec estática | Decisión del usuario |
| Organización de la spec | Un documento por versión: `src/main/resources/static/openapi/v1/shift-planner-api.yaml` (todos los contextos; se podrá trocear por contexto con `$ref` relativos cuando crezca) | Una spec por contexto (`v1/stores.yaml`, …) con una ejecución del generador por contexto | Un único contrato por versión para el frontend (un solo cliente generado, un solo documento en Swagger UI); generador y Swagger UI resuelven `$ref` relativos, así que trocear después no cambia nada |
| Paquete del código generado | `com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.v1.api` / `.v1.model` (una sola ejecución del generador) | Paquete del contexto store | Con una spec por versión los modelos de todos los contextos salen juntos; en `store` acabarían modelos de otros contextos. `shared` no depende de ningún contexto → sin ciclos en ArchUnit |
| Prefijo `/api/v1` | `servers: [{url: /api/v1}]` + `requestMappingMode=api_interface` → `@RequestMapping("${openapi.<title>.base-path:/api/v1}")` en la interfaz generada; rutas de la spec sin versión (`/stores`) | Rutas completas `/api/v1/stores` en cada path | Versión en un solo sitio; Swagger UI usa el mismo `servers`. Verificado en `SpringCodegen`/`api.mustache` 7.26.0: el modo por defecto (`controller`) pondría el prefijo en un controller que con `interfaceOnly` no se genera, así que hay que fijar `api_interface` |
| Opciones del generador | `generatorName=spring`, `library=spring-boot`, `interfaceOnly`, `useSpringBoot4`, `useJackson3`, `useTags` (→ `StoresApi`), `skipDefaultInterface`, `useResponseEntity`, `useBeanValidation`, `useSpringBuiltInValidation`, `openApiNullable=false`, `documentationProvider=none`, `annotationLibrary=none`, `hideGenerationTimestamp`, `requestMappingMode=api_interface`, `generateSupportingFiles=false` (si `ApiUtil` no hace falta) | Defaults | Interfaz abstracta (el compilador obliga a implementar todo el contrato), sin dependencias de swagger-annotations ni jackson-databind-nullable; validación nativa de Spring 7 en lugar de `@Validated` (evita conflictos de Hibernate Validator con constraints en métodos sobrescritos) |
| Nombres de schemas | `StoreRequest` (POST y PUT) y `StoreResponse` | `Store` + `modelNameSuffix=Dto` | No choca con el modelo de dominio `Store`; nombres legibles también para el cliente del frontend. Separar en Create/Update más adelante solo renombra clases generadas, no cambia el JSON |
| Swagger UI | `springdoc-openapi-starter-webmvc-ui` 3.1.1 (última, compilada contra Boot 4.1.0, swagger-ui 5.32.14 con el fix de DOMPurify) con `springdoc.swagger-ui.url=/openapi/v1/shift-planner-api.yaml` y `springdoc.enable-default-api-docs=false`; spec servida como recurso estático desde `static/` | `springdoc.api-docs.enabled=false` / webjar de swagger-ui a mano | Verificado en el código de 3.1.1: `api-docs.enabled=false` desactiva `SpringDocConfiguration` y con ella `SwaggerConfig` (desaparece la UI); `enable-default-api-docs=false` solo quita `/v3/api-docs` (el documento generado desde el código) |
| Id de la tienda | Fase 9: `UUID` v7 generado por Hibernate al persistir (`@UuidGenerator(style = VERSION_7)`); el dominio usa `UUID` sin `StoreId` y una tienda nueva tiene `id == null` | `StoreId` + v4 en el dominio (fases 2–8) / `bigint identity` | Decisión del usuario (2026-10-22): todos los UUID generados son v7; ids no enumerables en la API pública |
| Timestamps (sustituida por Auditoría) | Metadatos de persistencia: `timestamptz not null default now()` + `@CreationTimestamp`/`@UpdateTimestamp` en la entidad JPA; no entran en el dominio ni en la respuesta v1 | Dominio con `Clock` inyectado y expuestos en la API | No hay regla de negocio sobre ellos hoy; añadir `createdAt`/`updatedAt` a la respuesta después es compatible hacia atrás |
| Validación | Fase 9: spec con longitudes (`name` obligatorio, `maxLength: 100`; `address` opcional, `minLength: 1`, `maxLength: 255`); el constructor de `Store` valida con `== null`/`isBlank()`: `name` obligatorio, `address` opcional pero no en blanco → 400 `Blank`. Sin recorte ni regla de caracteres de control | Normalización y reglas Unicode (fases 4–8) | Decisión del usuario (2026-10-22) |
| PUT | Reemplazo completo (`address` ausente/null la borra) | PATCH parcial | Semántica estándar de PUT; un único schema de entrada |
| Error handler | `StoreExceptionHandler` en `store.infrastructure.adapter.in.rest`, `@RestControllerAdvice(assignableTypes = StoreController.class)`, extiende `ResponseEntityExceptionHandler`; `StoreNotFoundException` → 404; sobrescribe `handleMethodArgumentNotValid` y `handleHandlerMethodValidationException` para añadir `errors: [{field, message}]` | Advice sin heredar, manejando cada excepción a mano | La clase base ya da ProblemDetail para JSON mal formado, UUID inválido en la ruta, método/medio no soportado; `assignableTypes` acota al controller sin tocar el resto (el global será #5) |
| Borrado de tienda inexistente | 404 | 204 idempotente | Coherente con GET/PUT y con el criterio de aceptación |
| Listado | Paginado desde v1: query `page` (0-based, default 0) y `size` (default 20, max 100), orden por nombre (y `id` para desempate); respuesta `StorePage { content: [StoreResponse], page: PageMetadata { number, size, totalElements, totalPages } }` (misma forma que `PagedModel` de Spring Data con `VIA_DTO`). El puerto recibe `page` y `size` y devuelve `PageResult<T>(content, number, size, totalElements)` (record Java puro en `shared/domain`; fase 8: sustituye a `PageQuery`/`Page`); el adaptador JPA traduce a `PageRequest`/`Page` de Spring Data | Array sin paginar | Decisión del usuario: añadir paginación después rompería v1. `Page` de Spring no entra en application/dominio |
| Nombre único | No se impone | Índice único case-insensitive + 409 | Decisión del usuario |
| Concurrencia en PUT | `version bigint` + `@Version`; fase 9: `version` en el body de las respuestas (sin `ETag`) e `If-Match` numérico **obligatorio** en PUT: ausente o vacío → 428, no numérico o negativo → 400, no coincide → 412 (la decide `@Version`, también en carreras) | If-Match opcional / último gana / ETag `"<n>"` (fases 4–8) | Decisión del usuario (2026-10-19, 2026-10-22) |
| Validación del nombre | Sin `pattern` en la spec; fase 9: solo "no nulo ni en blanco" en el dominio (`isBlank()`), sin regla de caracteres de control | Regex en la spec / reglas Unicode (fases 4–8) | Una sola fuente de verdad; métodos clásicos por decisión del usuario |
| `FieldError.code` | Código estable: nombre de la constraint (`NotNull`, `Size`, `Min`, `Max`) o del invariante de dominio (`Blank`) | Solo `message` | `message` es legible y localizado (Accept-Language), no estable; los clientes usan `code` |
| Escrituras JPA (sustituida por "Guardado en el puerto de salida") | Entidad `Persistable<UUID>`; borrado con `@Modifying` que devuelve filas afectadas | `save()` con merge | Fase 8: borrado con `deleteById` sobre la entidad gestionada (ver Concurrencia en DELETE) |
| Concurrencia en DELETE | `If-Match` **obligatorio** también en DELETE (428 ausente, 412 no coincide). Fase 8: el caso de uso carga la tienda y compara la versión; `deleteById` borra la entidad gestionada en la misma transacción, así que Hibernate hace `delete … where version` y una carrera da `OptimisticLockingFailureException` → 412 | Opcional / sin precondición | Decisión del usuario (2026-10-19) |
| Idioma de los mensajes | Inglés fijo para todos los mensajes de error (bean validation y dominio), sin depender de `Accept-Language` ni del locale de la JVM | Localizar con `MessageSource` | Decisión del usuario: el frontend traduce a partir de `code` |
| Comparación de `If-Match` | Fase 9: entero (`int64`, `minimum: 0`) que Spring convierte a `long`, sin parseo propio; la comparación la hace `@Version` (merge + `where version`) | ETag fuerte parseado en el mapper (fase 8) / lista separada por comas (fases 5–7) | Decisión del usuario (2026-10-22) |
| Auditoría | `createdAt`, `createdBy`, `updatedAt`, `updatedBy` con Spring Data JPA Auditing (`@CreatedDate`…, `AuditorAware` = `"system"` hasta que haya auth); VO `Audit` en `shared/domain`; en el dominio y en `StoreResponse` (solo lectura). Sustituye a "Timestamps" | Solo fechas / solo BD | Decisión del usuario (revisión de diseño 2026-10-19) |
| Casos de uso | Una clase concreta por caso de uso con sufijo `UseCase` (`CreateStoreUseCase`, …, fase 8) en `store/application/usecase/`, `@Service` + `@Transactional`; sin interfaces `port/in` ni `StoreService` | Puertos de entrada + servicio | Decisión del usuario: una única implementación no justifica la interfaz |
| Parámetros de los casos de uso | Parámetros directos, sin records de comando; métodos semánticos (`create`, `get`, `list`, `update`, `delete`); la versión del cliente llega como `long version` y se pasa a la entidad vía `Audit.withVersion`, sin comparación manual | Commands / VO `IfMatch` / `execute(...)` | Decisión del usuario |
| Orden de listados | Fase 8: cada listado declara su orden con una `Specification` JPA (`StoreSpecifications.orderedByNameAndId()`) y un `PageRequest` sin `Sort`; Spring Data quita el `orderBy` en la query de conteo. El cliente no elige orden ni filtra | `PageQuery` con orden por defecto `id` (fases 6–7) / `sort` en la API | Decisión del usuario (2026-10-22) |
| Excepciones de dominio | Paquete `store/domain/exception/` | En `domain/` | Decisión del usuario |
| `Store.address` | `String` nullable | `Optional<String>` como componente | `Optional` es para retornos, no para campos |
| Adapter JPA | Solo traduce: sin búsquedas de existencia ni `StoreNotFoundException`; fase 8: no captura `OptimisticLockingFailureException`, la mapea a 412 sin `ETag` el `StoreExceptionHandler` | Comprobaciones en el adapter | Las reglas viven en los casos de uso |
| Guardado en el puerto de salida | Un único `save(Store)`; el adapter mapea el dominio completo (incl. `version` y auditoría) a la entidad y hace `saveAndFlush`: Hibernate comprueba `@Version` en el `merge` y en el `UPDATE … where version` y lanza `OptimisticLockingFailureException` (fase 8: llega al handler → 412). `@Version Long`: `null` = nunca persistida (persist), con versión → merge que comprueba la versión; el mapper solo copia versión y auditoría si el dominio trae auditoría (sin `Persistable`). Sustituye a `create`/`update`, `getReferenceById`, `MANDATORY` y la comparación manual | `create` + `update` con entidad cargada | Decisión del usuario (2026-10-19): el bloqueo optimista ya lo hace JPA |
| Swagger UI por perfil | Activo en todos los perfiles | Solo en `dev` | Aún no hay seguridad y la spec es pública por diseño; revisar cuando llegue la autenticación |

## Plan
### Fase 1 — Contrato v1, generación de código y Swagger UI
- Riesgo: medium (tooling de build nuevo: plugin, código generado, springdoc + swagger-core con Jackson 2 en el classpath)
- Ficheros previstos: `pom.xml` (plugin `openapi-generator-maven-plugin` 7.26.0 con las opciones de la tabla, dependencia `springdoc-openapi-starter-webmvc-ui` 3.1.1 con propiedad de versión), `src/main/resources/static/openapi/v1/shift-planner-api.yaml`, `src/main/resources/application.yaml` (`springdoc.*`), `src/test/java/com/frcalderon/shiftplanner/ApiDocumentationIT.java`
- Tests que la demuestran: `./mvnw -q compile` genera `StoresApi`, `StoreRequest`, `StoreResponse`, `StorePage`, `PageMetadata` en `target/generated-sources` (el plugin valida la spec); `ApiDocumentationIT` (RANDOM_PORT + `RestTestClient`, como `ShiftPlannerApplicationIT`): `GET /openapi/v1/shift-planner-api.yaml` 200, `GET /swagger-ui/index.html` 200, `GET /v3/api-docs/swagger-config` apunta a la spec propia, `GET /v3/api-docs` 404; `ArchitectureTest` en verde
- [x] Spec OpenAPI 3.x (3.0.3 o 3.1, la que soporte sin avisos el generador 7.26.0): `info.title` (fija el nombre de la propiedad `openapi.<title>.base-path`), `servers: /api/v1`, tag `Stores`, operaciones `listStores`, `getStore`, `createStore`, `updateStore`, `deleteStore` con `operationId`; `{id}` `format: uuid`; schemas `StoreRequest`, `StoreResponse` (`id`, `name`, `address`), `StorePage` y `PageMetadata` reutilizable; parámetros `page`/`size` en `components/parameters` con `minimum`/`maximum`/`default`, `ProblemDetail` y `ValidationProblemDetail` (`errors: [{field, message}]`); respuestas comunes en `components/responses` (`NotFound`, `BadRequest`) con `application/problem+json`; 201 con cabecera `Location`, 204 sin cuerpo
- [x] Plugin del generador en la fase `generate-sources`, salida en `target/generated-sources/openapi`, paquetes `com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.web.v1.{api,model}`; comprobar que la interfaz lleva `@RequestMapping("${openapi....base-path:/api/v1}")` y que no se generan `ApiUtil`, `HomeController`, `application.properties` ni `openapi.yaml`
- [x] Revisar las importaciones del código generado: Jackson 3 (`tools.jackson`) + `com.fasterxml.jackson.annotation` (las anotaciones no cambian de paquete en Jackson 3), `jakarta.validation`, `jakarta.annotation.Generated` disponibles sin dependencias extra; sin `io.swagger` ni `JsonNullable`
- [x] springdoc: `springdoc.swagger-ui.url=/openapi/v1/shift-planner-api.yaml`, `springdoc.enable-default-api-docs=false`; comprobar con `./mvnw dependency:tree` qué trae swagger-core (Jackson 2) y que no activa autoconfiguración de Jackson 2 en Boot 4
- [x] `./mvnw verify` en verde

### Fase 2 — Dominio, casos de uso y persistencia de tiendas
- Riesgo: high (migración de BD nueva; tabla vacía y sin datos previos, reversión con una migración compensatoria `drop table stores`)
- Ficheros previstos: `src/main/resources/db/migration/V2__create_stores_table.sql`; `shared/domain/{PageQuery, Page}.java`; `store/domain/{Store, StoreId, StoreNotFoundException}.java`; `store/application/port/in/{CreateStoreUseCase, GetStoreUseCase, ListStoresUseCase, UpdateStoreUseCase, DeleteStoreUseCase, CreateStoreCommand, UpdateStoreCommand}.java`; `store/application/port/out/StoreRepository.java`; `store/application/service/StoreService.java`; `store/infrastructure/adapter/out/persistence/{StoreJpaEntity, StoreJpaRepository, StorePersistenceAdapter, StorePersistenceMapper}.java` (todo bajo `src/main/java/com/frcalderon/shiftplanner/`); tests `store/domain/StoreTest`, `store/application/service/StoreServiceTest`, `store/infrastructure/adapter/out/persistence/StorePersistenceAdapterIT`
- Tests que la demuestran: `StoreTest` (crea con id nuevo, recorta el nombre, rechaza nombre nulo/vacío, dirección vacía → ausente, `update` conserva el id); `StoreServiceTest` con un doble en memoria del puerto `StoreRepository` (crear, obtener, 404 como `StoreNotFoundException` en get/update/delete, listar paginado ordenado por nombre); `PageQuery`/`Page` unit test (validación de rangos, `totalPages`); `StorePersistenceAdapterIT` con `@IntegrationTest(webEnvironment = RANDOM_PORT)` (mismo contexto que el resto de IT para reutilizarlo): guarda y lee, actualiza (cambia `updated_at`, no `created_at`), borra, `findAll(PageQuery)` paginado y ordenado (totales correctos, última página parcial); `ShiftPlannerApplicationIT` sigue verde con V2 aplicada y `ddl-auto=validate`
- [x] `V2__create_stores_table.sql`: `stores(id uuid primary key, name varchar(100) not null check (btrim(name) <> ''), address varchar(255), created_at timestamptz not null default now(), updated_at timestamptz not null default now())`
- [x] Dominio Java puro: `StoreId` (record sobre `UUID`, `newId()`), `Store` (record o clase inmutable con factoría `create(name, address)`, `update(name, address)` y la dirección como opcional en su API pública), `StoreNotFoundException(StoreId)`
- [x] Puertos de entrada (un caso de uso por interfaz, records de comando) y de salida (`save`, `findById`, `findAll(PageQuery)` → `Page<Store>`, `existsById`, `deleteById`); `ListStoresUseCase` recibe `PageQuery`; `StoreService` con `@Service` y `@Transactional` (`readOnly = true` en lecturas); en el borrado, `// TODO(#13): 409 si la tienda tiene asignaciones`
- [x] Persistencia: entidad con Lombok, `@Id UUID` asignado, timestamps con `@CreationTimestamp`/`@UpdateTimestamp` (`Instant`). Ojo: con id asignado `save()` de Spring Data hace `merge` (SELECT + INSERT); aceptable, o implementar `Persistable` si se quiere evitar. El adaptador actualiza la entidad cargada para no pisar `created_at`. La entidad no sale del paquete
- [x] `./mvnw verify` en verde (incluye `ArchitectureTest`)

### Fase 3 — Adaptador web, errores y extremo a extremo
- Riesgo: medium (contrato público nuevo)
- Ficheros previstos: `store/infrastructure/adapter/in/web/{StoreController, StoreWebMapper, StoreExceptionHandler}.java`; tests `store/infrastructure/adapter/in/web/StoreControllerTest` y `StoreApiIT`; `AGENTS.md`, `README.md`
- Tests que la demuestran: `StoreControllerTest` (`@WebMvcTest(StoreController.class)` + `@ActiveProfiles("test")`, casos de uso con `@MockitoBean`, `MockMvcTester`): 201 + `Location: .../api/v1/stores/{id}`, 200 en GET/PUT con el JSON esperado, listado con `page`/`size` y metadatos, 400 con `size` > 100 o `page` < 0, 204 en DELETE, 404 `application/problem+json`, 400 con `errors` por campo (nombre ausente, en blanco, demasiado largo), 400 con JSON mal formado y con id que no es UUID; `StoreApiIT` (RANDOM_PORT + `RestTestClient`): ciclo completo crear → leer → listar paginado → actualizar → borrar → 404 contra PostgreSQL real
- [x] `StoreController` (`@RestController`) implementa `StoresApi` sin anotaciones de mapeo propias; solo llama a casos de uso y mapea; `Location` con `ServletUriComponentsBuilder.fromCurrentRequest()`
- [x] `StoreWebMapper`: modelos generados ↔ comandos / dominio (sin entidades JPA, sin dependencias de `adapter.out`)
- [x] `StoreExceptionHandler` según la tabla de decisiones; `type`/`title` coherentes con lo documentado en la spec
- [x] Comprobar a mano con `./mvnw spring-boot:run`: Swagger UI "Try it out" contra `/api/v1/stores` funciona
- [x] `AGENTS.md` ("Convenciones propias" y "Estructura"): API First (spec por versión en `static/openapi/v<n>/`, código generado en `shared...web.v<n>`, controllers implementan la interfaz generada, nunca se edita lo generado), versionado por ruta vía `servers`, un error handler por contexto con `assignableTypes` hasta #5, Swagger UI en `/swagger-ui/index.html`. `README.md`: sección API/Swagger UI y quitar la frase obsoleta de que el perfil `test` excluye la BD
- [x] `./mvnw verify` en verde

### Fase 4 — Notas de la revisión y concurrencia optimista
- Riesgo: high (contrato: cabeceras `ETag`/`If-Match`, nuevos 412/428, `FieldError.code`; migración V2 cambia antes del merge)
- Ficheros previstos: spec v1, `V2__create_stores_table.sql` (+ `version`; V2 aún no está mergeada), dominio `Store`/excepciones, casos de uso y comando de update, `StoreService`, persistencia, `StoreController`, `StoreExceptionHandler`, tests, `AGENTS.md`/`README.md`
- Tests que la demuestran: `StoreTest`, `StoreServiceTest`, `StoreControllerTest`, `StorePersistenceAdapterIT`, `StoreApiIT` (ETag/If-Match, 412, 428, carrera, orden del listado, aislamiento)
- [x] ETag/If-Match obligatorio en PUT (428/412), `version` en BD y entidad
- [x] `FieldError.code`; quitar `pattern`; invariantes de nombre en dominio (blanco, caracteres de control)
- [x] `Persistable` y borrado en una consulta
- [x] NPE en `Store` con `address` null; `instance` `uri-reference`
- [x] IT aislados (sin `deleteAll` que dependa del orden) y orden del listado verificado
- [x] `./mvnw verify` en verde

### Fase 5 — Notas de la revisión de la fase 4
- Riesgo: high (contrato: DELETE pasa a exigir `If-Match`)
- Tests que la demuestran: `StoreTest`, `StoreServiceTest`, `StoreControllerTest`, `StoreApiIT`
- [x] DELETE con `If-Match` obligatorio (spec, servicio, handler, tests)
- [x] `If-Match` con listas y sin ceros a la izquierda
- [x] Mensajes de error en inglés fijo (test con `Accept-Language: es`)
- [x] Un único chequeo de versión (servicio) + captura en flush; construir la actualización antes de comparar versiones (todos los 400 antes del 412); 412 incluye el `ETag` actual
- [x] Nombre: rechazar separadores de línea/párrafo y caracteres de formato (Cf); NBSP-only cuenta como en blanco
- [x] `@Modifying(clearAutomatically = true, flushAutomatically = true)` en el borrado
- [x] Tests: PUT idéntico mantiene ETag, If-Match vacío/lista/ceros, imports en vez de FQN, estadísticas de Hibernate robustas (`clear()` antes de medir)
- [x] `./mvnw verify` en verde

### Fase 6 — Revisión de diseño del usuario
- Riesgo: high (contrato: auditoría en `StoreResponse`; migración V2 cambia antes del merge; refactor de capas)
- [x] Excepciones a `store/domain/exception/`; `Store.address` como `String` nullable; `Store` con `Audit`
- [x] Auditoría: columnas en V2, Spring Data JPA Auditing + `AuditorAware` `"system"`, `Audit` en `shared/domain`, campos en la spec
- [x] Casos de uso como clases concretas en `application/usecase/` con parámetros directos e `IfMatch`; quitar `port/in` y `StoreService`
- [x] Orden por defecto por `id` compartido; tiendas por `name, id`
- [x] Adapter sin lógica de negocio
- [x] Tests: casos de uso con Mockito (sin `InMemoryStoreRepository`), auditoría en IT
- [x] `AGENTS.md` (estructura de `application`, auditoría, orden) y `README.md`
- [x] `./mvnw verify` en verde

### Fase 7 — `save` único en el puerto de persistencia
- Riesgo: high (concurrencia optimista)
- [x] `StoreRepository.save(Store)`; `CreateStore`/`UpdateStore` lo usan
- [x] Adapter: `toEntity` completo + `saveAndFlush` + traducción de `OptimisticLockingFailureException`; sin `getReferenceById`/`MANDATORY`/comparación manual
- [x] Entidad: `isNew()` = `createdAt == null`, sin flag transitorio ni `@PostLoad`/`@PostPersist`
- [x] Tests: versión obsoleta → mismatch vía Hibernate; carrera en flush; alta = un solo INSERT; auditoría intacta en update
- [x] `./mvnw verify` en verde

### Fase 8 — Simplificación de la revisión del usuario (2026-10-22)
- Riesgo: high (concurrencia optimista; contrato de `If-Match`; paquetes del código generado)
- [x] Partir de los cambios del usuario: `StoreRepository` en `store/domain/repository`, `deleteById(StoreId)`, `save` sin capturar excepciones, `Audit` con `version`
- [x] Quitar `IfMatch`; `version` solo en `Audit` (no en `Store`); los casos de uso reciben `long version`
- [x] `If-Match` solo admite un ETag fuerte `"<n>"`; listas, `*`, débiles, vacíos o mal formados → 412 en el mapper REST
- [x] `OptimisticLockingFailureException` (carrera en flush o commit) → 412 sin `ETag` en el handler
- [x] `Page` → `PageResult`; quitar `PageQuery`; `findAll(int page, int size)`; orden con `Specification` JPA (tiendas `name, id`)
- [x] Casos de uso con sufijo `UseCase`
- [x] Paquetes `web` → `rest` (incluido el código generado) y `persistence` → `jpa`, clases incluidas
- [x] `ArchitectureTest`, `AGENTS.md`, `README.md`, spec actualizados
- [x] `./mvnw verify` en verde

### Fase 9 — Segunda simplificación del usuario (2026-10-22)
- Riesgo: high (contrato de API, concurrencia optimista)
- [x] Spec en inglés, con ejemplos; `StoreResponse.version` (int64, readOnly); `address` sigue opcional (`minLength: 1`)
- [x] `If-Match` numérico (`integer`/int64, obligatorio en PUT/DELETE; falta → 428; inválido o negativo → 400); sin cabecera `ETag` ni `Location`
- [x] `Store(UUID id, name, address, audit)` solo con validaciones (`name` no en blanco; `address` nula o no en blanco); sin `StoreId`, sin factorías ni normalización
- [x] UUID v7 generado por Hibernate (`@UuidGenerator(style = VERSION_7)`)
- [x] Sin comprobación manual de versión: la versión del cliente va a la entidad y `@Version` (merge + `where version`) decide; sin `StoreVersionMismatchException`; `OptimisticLockingFailureException` → 412 en el handler
- [x] Casos de uso con métodos semánticos (`create`, `get`, `list`, `update`, `delete`); `StoreController` sin `ok` ni `Location`
- [x] Mappers con MapStruct
- [x] V2 sin cambios (`address` sigue nullable); tests, `AGENTS.md`, `README.md`
- [x] `./mvnw verify` en verde

### Riesgos transversales
- **Migración de BD** (high): tabla nueva y vacía, sin expand/contract necesario; reversión con `V3__drop_stores_table.sql` si hiciera falta. No editar V2 una vez mergeada.
- **Contrato de API**: nuevo y público; a partir del merge, cambios incompatibles requieren `/api/v2`. Decidir la forma del listado ahora (ver preguntas abiertas) porque pasar de array a página es incompatible.
- **Build**: el código depende de la generación en `generate-sources`; IDEs deben marcar `target/generated-sources/openapi` como fuente (Maven lo hace solo). La CI no cambia.
- **Dependencias**: springdoc arrastra swagger-core con Jackson 2; verificar que no interfiere con Jackson 3 de Boot 4.
- **Seguridad**: Swagger UI y la spec quedan públicos en todos los perfiles (sin auth aún); `/v3/api-docs` desactivado.
- **Compatibilidad del handler**: el advice acotado no afecta a Actuator ni a futuros controllers; cuando llegue #5 habrá que fijar el orden (`@Order`) entre handler de contexto y global.

### Preguntas abiertas
- Resueltas el 2026-10-19: listado **paginado** desde v1; nombre **no único** (ver Decisiones).

## Recibo de revisión
```
base: 6ffee255026e1792d6565c3657f2199b91344ade   candidate: bbd8d6a69d2753d4   riesgo: high
tests: pass (./mvnw verify — 81 unit/slice incl. ArchitectureTest 6, 41 IT; smoke manual con spring-boot:run)
veredicto: approved
correcciones: 1 (ronda de fases 1–3)
```
- Fases 1–3: ronda 1 (b9e8ce3f7e32e491) changes-requested (nombre Unicode en blanco → 500; DELETE → 406);
  ronda 2 (77186a45faa7ae5b) approved.
- Fases 4–5 (adf9c981edad8a8c, c700a56ac08d0616), a petición del usuario: approved-with-notes; notas resueltas.
- Fase 6 (e2b15702e5448bf6), revisión de diseño del usuario: approved-with-notes; notas resueltas.
- Fase 7 (19e0d9815669c522), `save` único: approved-with-notes. Al cerrar notas, un test nuevo demostró que con
  `@Version long` un `merge` en versión 0 de una fila borrada la re-insertaba. Arreglo: `Long version`, sin
  `Persistable`, versión/auditoría solo para tiendas persistidas. Re-revisión (bbd8d6a69d2753d4): approved.
- Aceptado conscientemente: rechazo de ZWJ/ZWNJ en nombres; reglas de nombre más estrictas que el `CHECK` de BD;
  DELETE concurrente → 412; defaults `now()` en BD solo para inserts manuales.
- Fase 8 (e999070a82dab2fa), simplificación pedida por el usuario: approved-with-notes, sin bloqueantes
  (`./mvnw verify`: 68 unit/slice, 41 IT). Notas resueltas: tabla de Decisiones actualizada, árbol del README,
  comentario del porqué en `StoreJpaAdapter.deleteById`. Candidato final 78bf872c84b23fd0 (solo docs y un
  comentario; `./mvnw test` 68 en verde). Aceptado: un `If-Match` mal formado da 412 antes del 404 y de los
  400 de dominio, pero después de los 400 de bean validation y de UUID inválido.

- Fase 9 (2b738e00d7ef7a45), segunda simplificación del usuario: approved-with-notes, sin bloqueantes.
  Resueltas: tabla de Decisiones y criterio de `Location`; `If-Match` vacío documentado como 428 (+ test);
  `delete` hace `flush` como `save`. Candidato final 3e3930005279d273; `./mvnw verify` 63 unit/slice, 39 IT.
  Abiertas para el usuario: `\u0000` en `name`/`address` da 500 (PostgreSQL rechaza NUL) al no haber regla de
  caracteres; `errors[].field` es `ifMatch` en el 400 por negativo; alternativa a `@Mapping(ignore = "withVersion")`
  con un `toAudit` escrito a mano. Aceptado: un PUT idéntico no hace UPDATE y responde 200 con la versión leída.

- Revisión acotada post-fase 9 (candidato 15dab2b5badcdb67, riesgo medium): `StoreMapper` en application y
  rechazo de `\u0000`. approved-with-notes, sin bloqueantes. Notas: tests de auditoría con los mismos valores
  created/updated; el borrado reconstruye `Store` y re-ejecuta validaciones; NUL en `address` o en PUT sin IT.

## Registro
- 2026-10-10 — Creado. Issue movida a In progress. Decisiones del usuario: handler de errores por contexto, Swagger UI con spec propia, versión v1 en ruta.
- 2026-10-19 — Planificado (3 fases). Verificado: openapi-generator 7.26.0 (`requestMappingMode=api_interface` necesario con `interfaceOnly` para el prefijo de `servers`) y springdoc 3.1.1 (Boot 4.1; `enable-default-api-docs=false`, no `api-docs.enabled=false`). Pendiente: aprobación del plan y dos preguntas abiertas (paginación, nombre único).
- 2026-10-19 — Usuario: listado paginado, nombre no único. Plan aprobado → implementing.
- 2026-10-19 — Fase 1 implementada: spec v1 (3.0.3), generador (StoresApi + 6 modelos), springdoc 3.1.1, `ApiDocumentationIT`; `./mvnw verify` en verde (ArchitectureTest 5, IT 6).
- 2026-10-19 — Fase 2 implementada: V2 stores, `Page`/`PageQuery`, dominio (`Store`, `StoreId`, `StoreNotFoundException`), casos de uso, `StoreService`, persistencia JPA; `./mvnw verify` en verde (unit 20 incl. ArchitectureTest 5, IT 10).
- 2026-10-19 — Fase 3 implementada: `StoreController`/`StoreWebMapper`/`StoreExceptionHandler`, `StoreControllerTest`, `StoreApiIT`, AGENTS.md y README; pendiente la comprobación manual de Swagger UI.
- 2026-10-19 — Comprobación manual con `spring-boot:run`: CRUD, paginación, 400/404 ProblemDetail, Swagger UI y spec propia OK; `/v3/api-docs` 404.
- 2026-10-19 — Ronda de correcciones: (1) `InvalidStoreException` en dominio mapeada a 400 con `errors[]` (nombre en blanco Unicode ya no da 500); (2) respuestas de error de la spec declaran también `application/json` (DELETE con `Accept: application/json` ya no da 406); (3) `page` con `maximum: 1000000` y guarda `page*size` en `PageQuery`; (4) `Location` con `fromCurrentRequestUri()` (sin query string).
- 2026-10-19 — Re-revisión approved (candidato 77186a45faa7ae5b). Recibo registrado → ready.
- 2026-10-19 — Usuario pide cerrar las notas no bloqueantes; decide If-Match obligatorio en PUT. Fase 4 añadida → implementing.
- 2026-10-19 — Fase 4 implementada: `version`/`@Version` + ETag/If-Match (428/412, carrera traducida en el adaptador), `FieldError.code`, invariantes de nombre en dominio, `Persistable` + borrado en una consulta, IT aislados con `truncate`; `./mvnw verify` en verde (unit 54, IT 23).
- 2026-10-19 — Revisión fase 4 (candidato adf9c981edad8a8c): approved-with-notes. Usuario: If-Match obligatorio en DELETE, mensajes en inglés fijo. Fase 5 → implementing.
- 2026-10-19 — Fase 5 implementada: DELETE con `If-Match` (borrado condicionado a la versión), lista/ceros en `If-Match` (cabecera vacía → 412), mensajes en inglés (`spring.web.locale-resolver: fixed`), chequeo único de versión en el servicio con `ETag` en el 412, invariantes Unicode del nombre; `./mvnw verify` en verde (unit 73, IT 33).
- 2026-10-19 — Revisión fase 5 approved-with-notes; notas triviales resueltas. Recibo registrado (candidato 43cc399755b1672a) → ready.
- 2026-10-19 — Revisión de diseño del usuario: auditoría completa, casos de uso concretos sin commands (`IfMatch`), orden por defecto por id, excepciones en paquete propio, adapter sin lógica. Fase 6 → implementing.
- 2026-10-19 — Fase 6 implementada: auditoría (`Audit`, JPA Auditing, V2 + spec), casos de uso concretos con `execute(...)` e `IfMatch`, `PageQuery` con orden por defecto `id` (tiendas `name, id`), adapter sin lógica, excepciones en `domain/exception`; `./mvnw verify` en verde (unit 80, IT 37).
- 2026-10-19 — Revisión fase 6 approved-with-notes; notas resueltas. Recibo registrado (candidato 28af0ca1521ad546) → ready.
- 2026-10-19 — Usuario: el adapter no debe tener `update`; `save` + `@Version` ya detectan la versión obsoleta. Fase 7 → implementing.
- 2026-10-19 — Fase 7 implementada: puerto con `save` único (merge de dominio completo + `saveAndFlush`, `isNew()` = `createdAt == null`), sin `getReferenceById`/`MANDATORY`/comparación manual; `./mvnw verify` en verde.
- 2026-10-19 — Fase 7 + arreglo de `@Version Long` aprobados. Recibo registrado (candidato bbd8d6a69d2753d4) → ready.
- 2026-10-22 — Revisión del usuario: quitar `IfMatch` (versión en `Audit`), `PageResult`, sin `PageQuery` (orden con Specifications), sufijo `UseCase`, paquetes `rest`/`jpa`. Fase 8 → implementing.
- 2026-10-22 — Fase 8 implementada: `Audit.version` (sin `IfMatch`), `long version` en casos de uso `*UseCase`, `If-Match` de un solo ETag fuerte (412 en el mapper REST), `OptimisticLockingFailureException` → 412 en el handler, `PageResult` + `Specification` para el orden, paquetes `rest`/`jpa`; `./mvnw verify` en verde (unit 68 incl. ArchitectureTest 6, IT 41).
- 2026-10-22 — Revisión fase 8 approved-with-notes; notas resueltas. Recibo registrado (candidato 78bf872c84b23fd0) → ready.
- 2026-10-22 — Usuario: `PageResult.number` → `page` (la API mantiene `page.number`). Cambio S, `./mvnw verify` en verde (68 + 41). Candidato 90d0d997bb4b525e.
- 2026-10-22 — Revisión del usuario: spec en inglés con ejemplos, `version` en la respuesta, `If-Match` numérico sin `ETag`/`Location`, `Store` solo con validaciones (`name` obligatorio; luego `address` opcional pero no en blanco), sin `StoreId` (UUID v7), sin chequeo manual de versión ni `StoreVersionMismatchException`, MapStruct, métodos semánticos. Fase 9 → implementing.
- 2026-10-22 — Fase 9 implementada: spec en inglés con ejemplos y `version`, `If-Match` numérico sin `ETag`/`Location`, `Store` solo con validaciones, UUID v7 (Hibernate), sin comparación manual de versión (`OptimisticLockingFailureException` → 412), métodos semánticos, MapStruct; `./mvnw verify` en verde (unit 62 incl. ArchitectureTest 6, IT 39).
- 2026-10-22 — Revisión fase 9 approved-with-notes; notas triviales resueltas. Recibo registrado (candidato 3e3930005279d273) → ready.
- 2026-10-22 — Usuario: sin `Audit.withVersion`; `StoreMapper` MapStruct en `store/application/mapper` (`toUpdated`/`toDeleted`/`toAudit`) construye el `Store` a guardar o borrar. Refactor sin cambio de comportamiento (riesgo low, sin reviewer); `./mvnw verify` 63 + 39 en verde. Candidato 1e85185316ab91f2.
- 2026-10-22 — Usuario: rechazar `\u0000` en `name`/`address` (antes llegaba a PostgreSQL → 500; reproducido vía API). 400 con código `InvalidCharacter`; tests de dominio e IT. `./mvnw verify` 65 + 40 en verde. Candidato 15dab2b5badcdb67.
- 2026-12-07 — Revisión acotada de los dos últimos cambios: approved-with-notes, sin bloqueantes. Commit y PR contra `develop`.
- 2026-12-07 — commit 58c5c31, PR #38 contra develop: `Build and unit tests` en verde, mergeada; issue #8 cerrada (Done). Cerrado.
