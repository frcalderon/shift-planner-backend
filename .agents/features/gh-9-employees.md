---
slug: gh-9-employees
state: closed
size: L
risk: medium
plan_approved: yes
base: 800ce93
candidate: 5bd589dc22a6fd9d
tests: pass
review: approved-with-notes
corrections: 0
---

# GH-9 — Entidad Employee y API CRUD v1

## Objetivo
Segundo contexto de negocio: CRUD de empleados en `/api/v1/employees` copiando el patron de `store`
(API First, hexagonal, auditoria, `@Version` + `If-Match`, paginacion). Un empleado tiene nombre, email unico y
horas semanales contratadas por defecto. `currentBalance` queda fuera (#20).

## Contexto
- Issue: https://github.com/frcalderon/shift-planner-backend/issues/9. Base `800ce93` (GH-8 mergeada). Ultima migracion `V2__create_stores_table.sql`; la siguiente libre es **V3**.
- Patron real de store (difiere ligeramente de la seccion "Estructura" de AGENTS.md; se sigue el codigo):
  `domain/{Store, exception/*, repository/StoreRepository}`, `application/{usecase/*UseCase, mapper/StoreMapper}`,
  `infrastructure/adapter/in/rest/{StoreController implements StoresApi, StoreRestMapper, StoreExceptionHandler}`,
  `infrastructure/adapter/out/jpa/{StoreJpaEntity, StoreJpaRepository, StoreJpaAdapter, StoreJpaMapper, StoreSpecifications}`.
- Domain = `record Store(UUID id, String name, String address, Audit audit)` con invariantes en el constructor que lanzan `InvalidStoreException(field, code, message)`; rechaza `\0` (PostgreSQL).
- Casos de uso: una clase `@Service @Transactional` por operacion con parametros directos; `update/delete(id, long version, ...)`; la version la comprueba `@Version` (merge + `where version`); `OptimisticLockingFailureException` -> 412; `If-Match` obligatorio (428 ausente, 400 no numerico).
- Adapter JPA solo traduce: `saveAndFlush`, `delete` + `flush`, listado con `Specification` ordenada (`name, id`) y `PageRequest` sin `Sort`; `PageResult<T>` en `shared/domain`; id UUID v7 con `@UuidGenerator(VERSION_7)`; auditoria con `@CreatedDate/@CreatedBy/...` (columnas `created_at/by`, `updated_at/by`, `version bigint not null default 0`).
- Spec unica `src/main/resources/static/openapi/v1/shift-planner-api.yaml` (tag por contexto, `IfMatch`, `StoreId`, respuestas `BadRequest/NotFound/PreconditionFailed/PreconditionRequired`, `Audit` en respuesta). Se anade tag `Employees`; el generador produce `EmployeesApi`, `EmployeeRequest/Response/Page`.
- Tests de store a replicar: `StoreTest`, `*StoreUseCaseTest` (x5), `StoreControllerTest` (`@WebMvcTest`), `StoreJpaAdapterIT`, `StoreApiIT`.
- #5 (en paralelo, se asume que aterriza antes): `shared/domain/exception/{ResourceNotFoundException, BusinessRuleViolationException(code UPPER_SNAKE_CASE + props -> 409), DomainValidationException(field, code, message) -> 400}`, `shared/infrastructure/adapter/in/rest/ApiExceptionHandler` (abstracto, `CONTEXT_ORDER`), `GlobalExceptionHandler`, regla ArchUnit "`@RestControllerAdvice` => `@Order`", componentes de spec `BusinessProblemDetail` y respuesta `Conflict`. `EmployeeExceptionHandler extends ApiExceptionHandler` con `@Order(CONTEXT_ORDER)` y `assignableTypes = EmployeeController.class`, solo 412 y 428 (como store tras #5).
- Si #5 no ha aterrizado al implementar: rebasar sobre ella; no duplicar las bases.

## Criterios de aceptacion
- [x] Migracion `V3__create_employees_table.sql` aplica en PostgreSQL 18 con Flyway y `ddl-auto: validate`.
- [x] `GET /api/v1/employees` paginado (`page`, `size` igual que stores), orden `name, id`.
- [x] `GET /{id}` 200 / 404; `POST` 201; `PUT /{id}` 200 con `If-Match` obligatorio (412/428/400 como store); `DELETE /{id}` 204 con `If-Match` obligatorio.
- [x] Validacion 400 con `errors[{field,code,message}]`: `name` en blanco/larga, `email` ausente/formato/larga, `defaultContractedHours` ausente/negativa/> maximo/mas de 2 decimales.
- [x] Email duplicado (insensible a mayusculas) en POST y en PUT -> 409 `EMPLOYEE_EMAIL_TAKEN` (problem+json con `code`), tambien en carrera (violacion del indice unico).
- [x] PUT que conserva su propio email no da 409.
- [x] Respuesta incluye `id`, `name`, `email`, `defaultContractedHours` (2 decimales), `version` y auditoria, igual que store.
- [ ] Borrado con asignaciones/movimientos de saldo -> 409: diferido (ver Decisiones y Riesgos).
- [x] Errores usan las bases de #5; `ArchitectureTest` en verde; `./mvnw verify` en verde.

## Decisiones
| Decision | Elegido | Alternativa | Por que |
|---|---|---|---|
| Esquema | `employees(id uuid pk, name varchar(100) not null check (btrim(name)<>''), email varchar(254) not null, default_contracted_hours numeric(5,2) not null check (>= 0 and <= 168), created_at/by, updated_at/by, version bigint not null default 0)` | Horas en `varchar`/minutos int | `numeric(5,2)` coincide con la convencion BigDecimal 2 decimales |
| Unicidad de email | Se guarda tal cual; `create unique index uq_employees_email_lower on employees (lower(email))` | Guardar en minusculas / `citext` | Conserva lo que escribio el usuario y la unicidad es case-insensitive; `citext` exige extension |
| Comparacion en Java | `existsByEmail(email, excludeId)` con `lower(email) = lower(:email)` (JPQL) para el pre-check | Query nativa | Un solo criterio; la BD es la fuente de verdad (el indice) |
| Duplicado: pre-check y carrera | El caso de uso hace pre-check y lanza `EmployeeEmailTakenException extends BusinessRuleViolationException` (code `EMPLOYEE_EMAIL_TAKEN`, propiedad extra `email`). El adapter JPA captura `DataIntegrityViolationException` en `save` solo si la constraint es `uq_employees_email_lower` (por nombre, via causa `ConstraintViolationException`) y relanza la misma excepcion de dominio; otras violaciones se propagan (-> 500 del global) | Solo pre-check / handler web que traduzca `DataIntegrityViolationException` | La excepcion de dominio unica evita dos caminos de traduccion; el adapter "solo traduce" |
| Horas maximas | 168 (horas de una semana), minimo 0 inclusive; escala > 2 se rechaza con 400 (`code` `Scale`), no se redondea | Redondear con `setScale(2)` / max 80 | Limite objetivo e imposible de superar; rechazar evita perdida silenciosa. Se normaliza a escala 2 en el dominio (`10` -> `10.00`) |
| Validacion de email | Spec `format: email`, `maxLength: 254`; dominio: no nulo/blanco, sin `\0`, regex simple `local@dominio.tld` sin espacios (code `InvalidFormat`). Sin trim ni cambio de caso | Libreria externa / validar solo con bean validation | El dominio es Java puro y sigue siendo la barrera; regex simple, no RFC completo |
| `defaultContractedHours` obligatoria | Si (0 permitido) | Opcional con default 0 | Evita estado ambiguo; el cliente es explicito |
| PUT | Reemplazo completo (como store) | PATCH | Coherente |
| Borrado con dependencias | Ahora: FK inexistentes (tablas de #13/#20). Esas issues anadiran FK `ON DELETE RESTRICT` y la traduccion a 409 (`EMPLOYEE_HAS_ASSIGNMENTS`, etc.) en su caso de uso o en el adapter. No se anade traduccion generica de `DataIntegrityViolationException` | Traduccion generica ahora | No hay constraints que probar; un mapeo generico enmascararia errores reales y no se podria testear. Se deja `// TODO(#13/#20)` como en store |
| Ruta y paquetes | Paquete `com.frcalderon.shiftplanner.employee` espejo de `store`; spec con tag `Employees` en el mismo yaml | Spec separada | Decision previa de un solo contrato por version |
| Identificador / auditoria / If-Match / paginacion | Igual que store (UUID v7, `Audit`, `If-Match` obligatorio int64, `page`/`size` max 100) | - | Convencion ya aprobada |

Sin decisiones `PENDIENTE` de producto: todo cuadra con el patron existente. Unica pregunta opcional: confirmar que
168 h es el maximo aceptable (cambiarlo es una linea en spec, dominio y `check`).

## Plan

### Fase 1 — Dominio, casos de uso y persistencia de empleados
- Riesgo: medium (migracion nueva V3 con indice sobre `lower(email)`; tabla nueva sin datos)
- Ficheros previstos:
  - `src/main/resources/db/migration/V3__create_employees_table.sql`
  - `employee/domain/Employee.java`, `employee/domain/exception/{InvalidEmployeeException (extends DomainValidationException), EmployeeNotFoundException (extends ResourceNotFoundException), EmployeeEmailTakenException (extends BusinessRuleViolationException)}`, `employee/domain/repository/EmployeeRepository.java` (`save`, `findById`, `findAll(page,size)`, `existsByEmail(email, excludeId)`, `delete`)
  - `employee/application/mapper/EmployeeMapper.java`, `employee/application/usecase/{Create,Get,List,Update,Delete}EmployeeUseCase.java`
  - `employee/infrastructure/adapter/out/jpa/{EmployeeJpaEntity, EmployeeJpaRepository, EmployeeJpaAdapter, EmployeeJpaMapper, EmployeeSpecifications}.java`
- Tests que la demuestran:
  - `EmployeeTest`: invariantes (nombre, email formato/longitud/`\0`, horas negativas/>168/escala>2/normalizacion a 2 decimales, 0 y 168 validos).
  - `*EmployeeUseCaseTest` (x5, mismos dobles que store): 404, pre-check de email (create y update; update con su propio email OK; case-insensitive), version y paginacion.
  - `EmployeeJpaAdapterIT` (`@IntegrationTest`): round trip con 2 decimales, auditoria y `version`, orden `name,id`, indice unico por `lower(email)` -> `EmployeeEmailTakenException` en carrera (dos `save` con `A@x.com`/`a@x.com`), `existsByEmail` con exclusion, `check` de horas en BD, `OptimisticLockingFailureException` con version obsoleta.
- Verificacion: `./mvnw test` y `./mvnw verify` (Docker)
- [x] V3 y entidad JPA validan con `ddl-auto: validate`
- [x] Dominio, excepciones (sobre las bases de #5), casos de uso y adapter
- [x] Tests listados en verde; `ArchitectureTest` en verde

### Fase 2 — Contrato v1 y adaptador web
- Riesgo: medium (contrato publico nuevo; depende de #5 para `Conflict` y bases)
- Ficheros previstos:
  - `src/main/resources/static/openapi/v1/shift-planner-api.yaml` (tag `Employees`; `listEmployees`, `getEmployee`, `createEmployee`, `updateEmployee`, `deleteEmployee`; schemas `EmployeeRequest`, `EmployeeResponse`, `EmployeePage`; parametro `EmployeeId`; respuesta `409` con ejemplo `EMPLOYEE_EMAIL_TAKEN` en POST y PUT; ejemplos)
  - `employee/infrastructure/adapter/in/rest/{EmployeeController, EmployeeRestMapper, EmployeeExceptionHandler}.java`
- Tests que la demuestran:
  - `EmployeeControllerTest` (`@WebMvcTest`, casos de uso `@MockitoBean`): 201/200/204, listado con metadatos, 400 con `errors[]` por campo (email, horas, nombre), 404, 409 con `code` y `email` en la raiz, 412, 428, `If-Match` no numerico 400, y que un error inesperado cae en el global (500) detras del handler de contexto.
  - Compilacion (`generate-sources`) genera `EmployeesApi` y modelos sin avisos.
- [x] Spec con operaciones, schemas, `409` y ejemplos
- [x] Controller, mapper y handler (`@Order(CONTEXT_ORDER)`, extiende `ApiExceptionHandler`)
- [x] Tests listados en verde

### Fase 3 — Extremo a extremo, documentacion y cierre
- Riesgo: low
- Ficheros previstos: `src/test/java/.../employee/EmployeeApiIT.java`; `README.md` (si lista endpoints/codigos); `AGENTS.md` solo si hay algo estable nuevo
- Tests que la demuestran: `EmployeeApiIT` (`@IntegrationTest`, RANDOM_PORT): CRUD completo; orden y paginacion; 400 por campo; 409 `EMPLOYEE_EMAIL_TAKEN` en POST y PUT con otra capitalizacion; carrera concurrente de dos POST con el mismo email (uno 201, otro 409, nunca 500); 412/428; `If-Match` en DELETE; 404; horas con 2 decimales en JSON.
- [x] `EmployeeApiIT` en verde
- [x] `./mvnw verify` en verde
- [ ] Comprobacion manual opcional en Swagger UI (`spring-boot:run`)

## Riesgos
- **Dependencia de #5**: bases de excepciones, `ApiExceptionHandler` y `Conflict` en la spec. Rebasar antes de la fase 1; si cambian firmas, ajustar. Conflicto probable en el yaml (ambas tocan `components`).
- **Migracion**: V3 colisiona si otra rama (#13, #20...) toma el mismo numero; renumerar al mergear. Tabla nueva, reversion con migracion compensatoria `drop table employees`.
- **Contrato**: aditivo (endpoints nuevos). Cambiar el maximo de horas o las reglas de email despues es un cambio de contrato.
- **Concurrencia**: dos altas simultaneas con el mismo email: lo decide el indice unico; el test de carrera lo cubre.
- **`lower()` de PostgreSQL vs Java**: para email ASCII coincide; con Unicode puede diferir segun collation. El pre-check usa `lower()` en BD para ser coherente; la regex del dominio no impone ASCII.
- **Futuro (#13/#20)**: al anadir FKs `ON DELETE RESTRICT` el DELETE devolvera 500 hasta que esas issues traduzcan la violacion a 409; documentado como TODO en `DeleteEmployeeUseCase`.
- Seguridad/rendimiento: email es dato personal, no se loguea; indice `lower(email)` suficiente para el volumen esperado.

## Recibo de revision
Sonnet, riesgo medium, candidato 5bd589dc22a6fd9d: approved-with-notes, sin bloqueantes. Notas aceptadas: en PUT el pre-check de email va antes del control de versión (409 antes que 412); regex de email permisiva (400 igualmente); DELETE con FKs futuras dará 500 hasta #13/#20. Tests: 177 unit + 73 IT.

## Desviaciones respecto al plan (implementacion)
- Base real: `42f0d97` (develop con #5), no `800ce93`. No hizo falta rebasar; se usan las bases reales de #5
  (`shared/domain/exception/*`, `ApiExceptionHandler`, `Conflict`/`BusinessProblemDetail` ya existentes en la spec).
- `Conflict` generico de #5 no sirve para documentar `email`; se anade la respuesta `EmployeeEmailTaken` (409 con ejemplo `EMPLOYEE_EMAIL_TAKEN`) en POST y PUT.
- Textos de `IfMatch` y `PreconditionFailed` en la spec pasan de "store" a "resource" (solo descripcion, sin cambio de contrato).
- `existsByEmail(email, excludedId)` usa dos queries JPQL (con y sin exclusion) para evitar `:param is null` con UUID en PostgreSQL.
- El dominio tambien valida longitud maxima de `name` (100) y `email` (254) con code `Size`.
- Codes de horas en dominio: `NotNull`, `Min`, `Max`, `Scale`; la spec (bean validation) da `DecimalMin`/`DecimalMax` en la capa web para rangos.
- README actualizado con los endpoints de empleados. `AGENTS.md` sin cambios.
- Comprobacion manual opcional en Swagger UI: no realizada.

## Registro
- 2026-12-07 — Creado y planificado (worktree `gh-9`, rama `feature/GH-9-employees`, base `800ce93`). Pendiente aprobacion del plan.
- 2026-12-07 — Plan aprobado (max 168 h confirmado). Fases 1-3 implementadas; `./mvnw verify` en verde (177 tests unitarios/slice, 73 IT). Sin commit.

- 2026-12-08 — Cerrado: todas las issues del documento mergeadas en develop.
