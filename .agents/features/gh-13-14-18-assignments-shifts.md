---
slug: gh-13-14-18-assignments-shifts
state: closed  # draft | planned | implementing | checking | ready | closed | needs-decision
size: L                 # S | M | L
risk: medium            # low | medium | high
plan_approved: yes       # yes cuando el usuario aprueba el plan
base: b4f1e8b56e442d8de26cae14b5ab1a4534497a55
candidate: c69bd24af2b0d425 # hash del candidato congelado (candidate.sh)
tests: pass  # pending | pass | fail
review: approved-with-notes  # pending | approved | approved-with-notes | changes-requested
corrections: 1          # maximo 1
---

# GH-13/14/18 — Asignaciones semanales, turnos y horas planificadas

## Objetivo
Asignar empleados a una tienda en una semana ISO con sus horas contratadas (#13), registrar los turnos de cada
asignacion (#14) y calcular horas planificadas frente a contratadas (#18). Es el nucleo que consumiran #15 (solapes),
#16 (horario de tienda), #19 (vista semanal), #21 (cierre de semana). Tres issues, tres fases, cada una su rama
`feature/GH-<n>-<slug>` y su PR contra `develop`, mergeadas en orden 13 → 14 → 18.

## Contexto
- Referencias vinculantes: `AGENTS.md`, contextos `store` y `employee` (casos de uso concretos `*UseCase` con un metodo
  publico; `domain/{exception,repository}`; `adapter/out/jpa`; `adapter/in/rest` con controller que implementa la
  interfaz generada, `RestMapper` MapStruct y `*ExceptionHandler` extendiendo `ApiExceptionHandler` con
  `@Order(CONTEXT_ORDER)`), spec `src/main/resources/static/openapi/v1/shift-planner-api.yaml` (API First).
- `develop` (06ee239): migraciones `V1`, `V2` (stores), `V3` (employees). `shared/domain` solo tiene `Audit`,
  `PageResult` y `exception/*`. Plan de schedules (`gh-10-12-store-hours`, otro worktree, no mergeado): `V4` defaults,
  `V5` overrides (#11), `IsoWeek` en `shared/domain` (#11), contexto `schedule` (`schedule → store`), horas `HH:mm`
  estrictas, `DayHours` con rejilla de 15 min, `opensAt < closesAt` estricto (max `23:45`), codigos de 400
  `InvalidTimeGranularity`, `InvalidTimeRange` (reportado en el campo de fin), `InvalidTimeFormat`, `InvalidIsoWeek`.
- `DeleteStoreUseCase` y `DeleteEmployeeUseCase` tienen `TODO(#13...)` y borran vía `repository.delete(...)` (merge +
  `DELETE ... where id and version`). El adaptador de employee ya traduce `DataIntegrityViolationException` por nombre
  de constraint (email unico) → patron a copiar.
- `Employee.defaultContractedHours` (`BigDecimal` escala 2, 0–168). Listados: `Page`/`Size` + `*Page`.
- Existencia entre contextos: `GetStoreUseCase.get(UUID)` y `GetEmployeeUseCase.get(UUID)` lanzan 404.

## Criterios de aceptacion
- [ ] (#13) `POST /api/v1/stores/{storeId}/weeks/{year}/{week}/assignments` `{employeeId, contractedHours?}` → 201 con
      `contractedHours` por defecto = `employee.defaultContractedHours`; duplicado (tienda, empleado, anio, semana) →
      409 `EMPLOYEE_ALREADY_ASSIGNED`; tienda o empleado inexistente → 404; semana ISO invalida → 400.
- [ ] (#13) `GET` de la misma ruta lista las asignaciones de la semana (con datos basicos del empleado, orden estable).
- [ ] (#13) `PUT /assignments/{id}` (If-Match) cambia `contractedHours` (≥0, ≤168, 2 decimales, si no 400); 412 con version
      obsoleta, 428 sin cabecera. `DELETE /assignments/{id}` (If-Match) → 204 y elimina sus turnos (cascada).
- [ ] (#13) Borrar un empleado o una tienda con asignaciones → 409 `EMPLOYEE_HAS_ASSIGNMENTS` / `STORE_HAS_ASSIGNMENTS`;
      sin asignaciones se borran como hasta ahora (incluidos los horarios de schedule por cascada).
- [ ] (#14) CRUD de turnos: `GET /assignments/{assignmentId}/shifts`, `POST /shifts` (body con `assignmentId`),
      `GET/PUT/DELETE /shifts/{id}` (PUT/DELETE con If-Match); 400 si `startTime >= endTime`, fuera de rejilla de 15 min,
      formato distinto de `HH:mm` o `dayOfWeek` fuera de 1–7; 404 asignacion/turno inexistente.
- [ ] (#18) `GET /assignments/{id}/hours` → `{contractedHours, plannedHours, difference = planned - contracted}`;
      sin turnos → `plannedHours 0.00`; turnos partidos suman; `09:45–14:00` = `4.25`.
- [ ] Calculo en dominio, reutilizable por lotes (sin N+1) por #19/#21.
- [ ] Spec actualizada por fase (generador compila, `ApiDocumentationIT` verde), `ArchitectureTest` verde,
      `./mvnw verify` verde por fase.

## Decisiones
| Decision | Elegido | Alternativa | Por que |
|---|---|---|---|
| Contexto | Un contexto nuevo `planning` (asignaciones + turnos + horas). Dependencias `planning → store`, `planning → employee`; `store`, `employee` y `schedule` no conocen `planning` | Contextos `assignment` y `shift` separados | Turno y asignacion son un agregado de facto (cascada, horas = contratadas + turnos); dos contextos darian `shift → assignment` y un endpoint de horas en medio. #16 anadira `planning → schedule` (via `StoreScheduleResolver`), sin ciclo porque `schedule → store` solo. Hay que actualizar la lista de contextos de `AGENTS.md` |
| Comprobar existencia de tienda/empleado | Casos de uso de `planning` llaman a `GetStoreUseCase.get` / `GetEmployeeUseCase.get` (application→application, como `schedule`) | Puerto de salida propio + adaptador | Menos codigo; ArchUnit lo admite. Empleado inexistente en el body → 404 `EmployeeNotFound` (default; la alternativa 400/422 no aporta) |
| `IsoWeek` | Si #11 no esta mergeado al empezar #13, #13 crea `shared/domain/IsoWeek` con **exactamente** la forma del plan de #11 (record validado, `week` 1–53 segun anio ISO, anios 2000–2100, `of(LocalDate)`, `monday()`, `days()`, `InvalidIsoWeek` como `DomainValidationException(field, "InvalidIsoWeek")`) y su `IsoWeekTest`; el que llegue segundo al rebase se queda con el fichero ya presente y descarta el suyo | Esperar a #11; o un VO propio en `planning` | #13 no puede esperar y un duplicado divergente romperia el contrato. Misma ruta y API = conflicto trivial. Se valida la semana **antes** de consultar tienda/empleado (400 antes que 404), igual que en schedule |
| Actualizar horas contratadas | **`PUT /assignments/{id}`** con body `{contractedHours}` (obligatorio) e `If-Match`; mismo patron que stores/employees | `PATCH` como dice la issue | `AGENTS.md`: If-Match en PUT/DELETE y "PUT reemplaza"; el unico campo editable es `contractedHours`, asi que PUT == PATCH y no hay semantica de merge que definir. Desviacion consciente de la issue: anotar en la PR y comentario en la issue |
| Recursos con `Audit` + `@Version` | `WeeklyAssignment` y `Shift` llevan `Audit`; respuestas exponen `version`; PUT/DELETE de ambos exigen `If-Match` (412/428 por handler de contexto, copia de `EmployeeExceptionHandler`) | Sin version en turnos | Convencion del proyecto para recursos editables; #19/#20 editaran turnos desde UI concurrente |
| Tipo del dominio | `WeeklyAssignment(UUID id, UUID storeId, UUID employeeId, IsoWeek week, BigDecimal contractedHours, Audit audit)`; `Shift(UUID id, UUID assignmentId, DayOfWeek day, LocalTime startTime, LocalTime endTime, Audit audit)`. Referencias por id, nunca entidades de otros contextos | Guardar `Employee`/`Store` dentro | Evita acoplar dominios; la respuesta de listado resuelve nombres de empleado en el caso de uso (lote, ver riesgos) |
| Validacion de `contractedHours` | En el constructor del record: no nulo, ≥0, ≤168, escala ≤2 → `setScale(2)`; `InvalidAssignmentException extends DomainValidationException` con codigos `NotNull`/`Min`/`Max`/`Scale` (como `Employee`). Constante propia en `planning` (no se importa la de employee) | Reusar `Employee.MAX_CONTRACTED_HOURS` | Dominios desacoplados; mismo limite |
| Validacion basica de turno | Constructor de `Shift`: dia 1–7 (`DayOfWeek`), horas no nulas, minutos multiplo de 15 y segundos 0 (`InvalidTimeGranularity`), `start < end` (`InvalidTimeRange`, campo `endTime`), `InvalidShiftException extends DomainValidationException`. API: `dayOfWeek` entero 1–7 y `HH:mm` parseado en el mapper REST (`InvalidTimeFormat`) | Compartir ya con `schedule` | Mismos codigos que schedule para que el front traduzca igual. La regla de rejilla queda duplicada con `DayHours`; extraer a `shared/domain` solo cuando ambos esten en `develop` (nota, no bloquea) |
| Reglas futuras (#15 solape, #16 horario tienda, #22 semana bloqueada) | `planning/application/rule/ShiftRules` (`@Component`) con `check(WeeklyAssignment, Shift candidate)`, invocado desde `CreateShiftUseCase` y `UpdateShiftUseCase` justo antes de guardar; en #14 solo lleva `// TODO(#15)`, `// TODO(#16)`, `// TODO(#22)`. `DeleteShift/DeleteAssignment/UpdateAssignment` llevan `TODO(#22)` | Comentarios sueltos en cada caso de uso (precedente de gh-10-12) | El usuario pidio un sitio limpio; un unico punto evita divergencia entre alta y edicion. Coste: clase casi vacia hasta #15 |
| Borrado con dependientes | FK `weekly_assignments.store_id → stores(id)` y `employee_id → employees(id)` **`on delete restrict`**; `shifts.assignment_id → weekly_assignments(id)` **`on delete cascade`**. `JpaAdapter` de store y employee captura `DataIntegrityViolationException` por nombre de constraint (`fk_weekly_assignments_store/_employee`) y lanza `StoreHasAssignmentsException` / `EmployeeHasAssignmentsException` (`BusinessRuleViolationException`, 409, extra `id`: UUID); el `delete` del adaptador hace `flush` para que la violacion salga dentro del metodo; se quitan los `TODO(#13)` (el `TODO #20` de employee se mantiene) | Casos de uso de store/employee que consulten a `planning` (ciclo, prohibido); evento | Sin acoplamiento y atomico (cubre la carrera). **Coherencia con schedule**: store sin asignaciones → cascada de horarios (V4/V5); store con asignaciones → RESTRICT aborta todo el DELETE y no se borra nada (horarios incluidos). Ambos comportamientos se prueban en IT |
| Duplicado de asignacion | `existsBy(store, employee, week)` previo → `EmployeeAlreadyAssignedException` (`EMPLOYEE_ALREADY_ASSIGNED`, extras `employeeId`) + indice unico `(store_id, employee_id, year, week_number)` y traduccion en el adaptador para la carrera | Solo indice | Mismo patron que email unico |
| Listado de asignaciones de la semana | Sin paginacion: respuesta `{items: [...]}` ordenada por nombre de empleado, `id` (acotada por plantilla de la tienda; #19 la necesita completa). Cada item: `id, storeId, employeeId, employeeName, year, week, contractedHours, version` | `Page`/`Size` | Una semana de una tienda es pequena y acotada; paginar rompe la vista semanal. Nombres de empleados en lote (un `findAllById`, no N consultas) |
| Respuesta de horas | `AssignmentHours(contractedHours, plannedHours)` con `difference()` en dominio; JSON `number` con 2 decimales | Calcular en el controller | Reutilizable por #19/#21 |
| Calculo de horas (dominio) | `Shift.durationMinutes()`; `PlannedHours.of(Collection<Shift>)` suma minutos (long) y convierte una sola vez a `BigDecimal` escala 2 (`minutos/60`, exacto en rejilla de 15 min); `PlannedHours.byAssignment(Collection<Shift>)` → `Map<UUID, BigDecimal>` para lotes. `ShiftRepository.findByAssignmentIds(Collection<UUID>)` (una consulta) | Sumar `BigDecimal` por turno | Exactitud y un solo punto de verdad; el lote evita N+1 en #19/#21 |
| Ruta de turnos | `POST /shifts` con `assignmentId` en body e **inmutable** (el PUT no lo acepta); no se reasigna un turno a otra asignacion | PUT con `assignmentId` | Evita revalidar reglas entre semanas/tiendas; mover = borrar y crear |
| Auth | Fuera de alcance (modelo de roles en discusion) | — | Indicacion del usuario |

## Plan
### Fase 1 (issue #13) — Asignaciones semanales
Rama `feature/GH-13-weekly-assignments`. Primera; se mergea antes que #14.
- Riesgo: medium (contexto nuevo, migracion, contrato publico, cambio de comportamiento de borrado de store/employee, `IsoWeek` compartido)
- Ficheros previstos (bajo `src/main/java/com/frcalderon/shiftplanner/` salvo indicacion):
  - `src/main/resources/db/migration/V6__create_weekly_assignments.sql` (V5 reservada a #11; **renumerar al rebasar**; no
    editar una migracion ya mergeada). Tabla con `id uuid pk`, `store_id`, `employee_id`, `year`, `week_number`
    (check 1–53), `contracted_hours numeric(5,2)` (check 0–168), auditoria y `version` como employees, FKs restrict con
    nombres explicitos, `unique (store_id, employee_id, year, week_number)`, indice por `employee_id`
  - `shared/domain/IsoWeek.java` (si #11 aun no esta; ver Decisiones)
  - `planning/domain/WeeklyAssignment.java`; `planning/domain/exception/{InvalidAssignmentException, AssignmentNotFoundException, EmployeeAlreadyAssignedException}`; `planning/domain/repository/WeeklyAssignmentRepository.java` (`save`, `findById`, `findByStoreAndWeek`, `existsByStoreAndEmployeeAndWeek`, `delete`)
  - `planning/application/mapper/WeeklyAssignmentMapper.java` (`toUpdated`, `toDeleted`)
  - `planning/application/usecase/{CreateAssignmentUseCase, ListWeekAssignmentsUseCase, UpdateAssignmentUseCase, DeleteAssignmentUseCase}.java`
  - `planning/infrastructure/adapter/out/jpa/{WeeklyAssignmentJpaEntity, WeeklyAssignmentJpaRepository, WeeklyAssignmentJpaAdapter, WeeklyAssignmentJpaMapper}.java`
  - `planning/infrastructure/adapter/in/rest/{AssignmentController, PlanningRestMapper, PlanningExceptionHandler}.java` (handler con 412/428 como employee; si #14 anade `ShiftController`, se amplia `assignableTypes`)
  - `store/domain/exception/StoreHasAssignmentsException.java`, `employee/domain/exception/EmployeeHasAssignmentsException.java`; ajustes en `StoreJpaAdapter`/`EmployeeJpaAdapter` (+ `flush`) y en `DeleteStoreUseCase`/`DeleteEmployeeUseCase` (quitar `TODO(#13)`); spec: respuestas 409 reutilizables y documentar los 409 nuevos en `DELETE /stores/{id}` y `DELETE /employees/{id}`
  - Spec: tag `Assignments`, paths `/stores/{storeId}/weeks/{year}/{week}/assignments` (GET, POST) y `/assignments/{id}` (PUT, DELETE), parametros `year`/`week` (`week` 1–53), schemas `AssignmentRequest`, `AssignmentUpdateRequest`, `AssignmentResponse`, `AssignmentList`, ejemplos al final de cada bloque (facilita rebase con #11)
  - `AGENTS.md`: contexto `planning` en la estructura y regla `planning → store/employee`
  - `src/test/.../ArchitectureTest` sin cambios de regla; comprobar que pasa
- Tests que la demuestran: `IsoWeekTest` (si se crea aqui); `WeeklyAssignmentTest` (≥0, ≤168, escala, nulos, `setScale(2)`); casos de uso con Mockito (default desde empleado, valor explicito, tienda/empleado 404, duplicado 409, semana invalida 400 antes de consultar, update/delete 404); `@WebMvcTest` del controller (201/200/204, 400 con `errors[].field/code`, 404, 409, 412, 428, If-Match no numerico 400); `WeeklyAssignmentJpaAdapterIT`; `AssignmentApiIT`: ciclo POST → GET → PUT → DELETE, duplicado, carrera de dos POST sin 500, PUT con version obsoleta 412, `check` de BD rechaza datos invalidos, **borrar empleado con asignacion → 409 y sin ella 204, borrar tienda con asignacion → 409 y no borra horarios, sin asignacion → 204 y cascada de horarios**; ITs existentes limpian con `truncate ... cascade`
- [x] `IsoWeek` presente en `shared/domain` (propio o el de #11)
- [x] Migracion y entidad/adaptador JPA (UUID v7, `@Version`, auditoria)
- [x] Dominio + casos de uso + `ShiftRules` aun no (llega en #14)
- [x] Controller, mapper, handler y spec
- [x] 409 de borrado de tienda/empleado (FK restrict + traduccion + IT)
- [x] `AGENTS.md` actualizado
- [x] `./mvnw verify` en verde. Hecho cuando: criterios #13 verificados en IT y spec valida para el generador

### Fase 2 (issue #14) — Turnos
Rama `feature/GH-14-shifts`. Parte de `develop` con #13 mergeada.
- Riesgo: medium (migracion, contrato publico, punto de extension para #15/#16/#22)
- Ficheros previstos:
  - `src/main/resources/db/migration/V7__create_shifts.sql` (provisional; renumerar al rebasar): `shifts(id, assignment_id fk on delete cascade, day_of_week smallint check 1–7, start_time time, end_time time, auditoria, version)`, checks `start_time < end_time`, minutos multiplo de 15 y segundos 0 (mismos que schedule), indice `(assignment_id)`
  - `planning/domain/Shift.java`; `planning/domain/exception/{InvalidShiftException, ShiftNotFoundException}`; `planning/domain/repository/ShiftRepository.java` (`save`, `findById`, `findByAssignmentId`, `delete`)
  - `planning/application/mapper/ShiftMapper.java`; `planning/application/rule/ShiftRules.java` (con TODOs #15/#16/#22)
  - `planning/application/usecase/{CreateShiftUseCase, ListAssignmentShiftsUseCase, GetShiftUseCase, UpdateShiftUseCase, DeleteShiftUseCase}.java`
  - `planning/infrastructure/adapter/out/jpa/{ShiftJpaEntity, ShiftJpaRepository, ShiftJpaAdapter, ShiftJpaMapper}.java`
  - `planning/infrastructure/adapter/in/rest/{ShiftController, mapper de HH:mm}`; `PlanningExceptionHandler.assignableTypes` ampliado
  - Spec: tag `Shifts`, paths `/assignments/{assignmentId}/shifts` (GET), `/shifts` (POST), `/shifts/{id}` (GET, PUT, DELETE), schemas `ShiftCreateRequest`, `ShiftUpdateRequest`, `ShiftResponse`, `ShiftList`
- Tests que la demuestran: `ShiftTest` (valido; `09:07`, segundos, `start==end`, `start>end`, dia 0/8, nulos; `durationMinutes`); casos de uso (404 asignacion, `ShiftRules` invocado en alta y edicion con el candidato, update/delete 404); `@WebMvcTest` (201/200/204, `errors[].field/code` para `startTime`/`endTime`/`dayOfWeek`, formato `HH:mm` invalido, 412/428); `ShiftJpaAdapterIT`; `ShiftApiIT`: ciclo completo, turnos partidos en el mismo dia permitidos, listado ordenado por dia/hora, `check` de BD, **borrar la asignacion borra sus turnos (cascada)**, turnos de otra asignacion no aparecen
- [x] Migracion + persistencia
- [x] Dominio, `ShiftRules` (punto de extension), casos de uso
- [x] Controller + spec + handler
- [x] `./mvnw verify` en verde. Hecho cuando: criterios #14 verificados en IT

### Fase 3 (issue #18) — Horas planificadas y diferencia
Rama `feature/GH-18-assignment-hours`. Parte de `develop` con #13 y #14 mergeadas. Sin migracion.
- Riesgo: low (solo lectura y calculo en dominio)
- Ficheros previstos:
  - `planning/domain/{PlannedHours, AssignmentHours}.java`; `ShiftRepository.findByAssignmentIds(Collection<UUID>)` + adaptador
  - `planning/application/usecase/GetAssignmentHoursUseCase.java`
  - `planning/infrastructure/adapter/in/rest/AssignmentHoursController` (o metodo en `AssignmentController`); spec: `/assignments/{id}/hours`, schema `AssignmentHours`
  - `AGENTS.md`: nota de que #19/#21 deben usar `PlannedHours`/`findByAssignmentIds`
- Tests que la demuestran: `PlannedHoursTest` (sin turnos = `0.00`, `09:45–14:00` = `4.25`, turno partido `09:00–13:00 + 17:00–21:00` = `8.00`, `00:15` = `0.25`, escala siempre 2, `byAssignment` agrupa y devuelve entrada para asignaciones sin turnos solo si se piden); `AssignmentHoursTest` (`difference` positiva, negativa y cero); caso de uso (404); `@WebMvcTest`; IT: asignacion con turnos partidos, diferencia negativa/positiva, otro empleado no influye, `findByAssignmentIds` en una consulta
- [x] Calculo en dominio + lote
- [x] Caso de uso, endpoint y spec
- [x] `./mvnw verify` en verde. Hecho cuando: criterios #18 verificados (unit + IT)

### Riesgos transversales
- **Migraciones** (medium): dos tablas nuevas y vacias, sin expand/contract; compensacion con `drop table`. Numeracion V6/V7 provisional (V4/V5 de schedule); renumerar en el rebase antes de abrir cada PR. FK restrict sobre `stores`/`employees` cambia el comportamiento del DELETE existente: hoy no hay asignaciones, asi que sin impacto en datos.
- **Contrato de API** (medium): nuevo y publico en v1. Desviacion PUT vs PATCH respecto a la issue (anotada). Los 409 nuevos de `DELETE /stores/{id}` y `/employees/{id}` amplian el contrato de endpoints existentes (compatible: antes era un TODO).
- **ArchUnit**: `planning → store, employee` unidireccional; `store`/`employee` no pueden importar `planning` (por eso la traduccion por constraint en los adaptadores). `shared` no importa contextos (`IsoWeek` solo usa `java.time`). El handler de contexto exige `@Order(CONTEXT_ORDER)`.
- **Concurrencia**: duplicados concurrentes → indice unico + traduccion (sin 500); ediciones concurrentes → `If-Match`/`@Version`; la carrera "borrar tienda mientras se crea una asignacion" la cubre la FK.
- **Coordinacion con #10–#12**: `IsoWeek` identico en ambos planes; migraciones y spec se solapan solo por adicion (anadir bloques al final de tags/schemas/ejemplos); duplicacion temporal de la regla de rejilla de 15 min.
- **Rendimiento**: listado semanal resuelve nombres en lote; horas por lote (`findByAssignmentIds`) para #19/#21; indices por `employee_id` y `assignment_id`.
- **Tests existentes**: los IT de store/employee que limpian tablas deben usar `truncate ... cascade` o incluir las tablas nuevas.
- **Futuro**: #15/#16/#22 se enganchan en `ShiftRules` y en los `TODO(#22)` de los casos de uso; #17 (cambio de horario de tienda) tendra que consultar turnos de `planning` desde `schedule` → cuidado: `schedule → planning` crearia ciclo con `planning → schedule` (#16); resolverlo entonces con puerto/evento (anotado, fuera de alcance).

### Preguntas abiertas
Ninguna bloqueante. Defaults elegidos que el usuario puede revertir al aprobar: PUT en vez de PATCH; empleado inexistente en body → 404; listado semanal sin paginar.

## Recibo de revision
<Lo rellena receipt-review: una por fase/PR.>

## Registro
- 2026-12-07 — Creado y planificado (3 fases: #13 → #14 → #18) sobre base 06ee239. `plan_approved: no`.
- 2026-12-07 — Fase 1 (#13) implementada en worktree `gh-13` sobre develop 1bff8b6: migración `V7`, FKs `on delete no action` (no restrict), contexto `planning`, `ListEmployeesByIdUseCase`, 409 de borrado, spec y AGENTS.md. `./mvnw test` 284 ok, `./mvnw verify` 284 unit + 117 IT ok. Sin commit.
- 2026-12-07 — Recibo #13: rebase (ff a develop 6e5b1e5, stash pop) con #20/#23/#12/#25; conflictos resueltos conservando ambos 409 (assignments y balance movements) en store/employee, spec regenerada desde develop + bloque Assignments (los 409 de DELETE usan `Conflict` genérico con ambos códigos en la descripción); helper `violatesConstraint` triplicado extraído a `shared/infrastructure/adapter/out/jpa/ConstraintViolations.isViolationOf` (sin cambio de comportamiento). `./mvnw clean verify`: 324 unit + 146 IT ok.
- 2026-12-07 — Fase 2 (#14) implementada sobre develop 631b7ca: `V8__create_shifts.sql` (FK cascade a `weekly_assignments`), `Shift`, `ShiftRules` (punto de extensión #15/#16/#22 invocado en alta y edición), `GetAssignmentUseCase`, `findByAssignmentIds`, CRUD `/shifts`, spec. `./mvnw clean verify`: 355 unit + 162 IT ok. Sin commit.
- 2026-12-07 — Corrección acotada #14 (corrections: 1): `findByAssignmentIds` ordenado (asignación, día, inicio, id) con IT de orden y colección vacía; nota en `TODO(#15)` sobre excluir el propio turno en edición; `parseDay` lanza `InvalidShiftException(dayOfWeek, Range)` en vez de `DateTimeException`.
- 2026-12-07 — Rebase #14 sobre develop 9389dbf (#27 seguridad, #23/#24, #50): spec regenerada desde develop + bloque Shifts con `401 Unauthorized`, AGENTS.md con ambos párrafos; V8 sigue libre. Tests adaptados a auth (`ShiftApiIT` con `TestTokens` y `createdBy` = admin, caso 401; `ShiftControllerTest` con `SecurityConfig`/`TestJwts`, caso 401) y casos nuevos de PUT `{}` con un error por campo (#50). Sin cambios de producción.
- 2026-12-07 — Fase 3 (#18) implementada sobre develop b4f1e8b: `PlannedHours` (`of`, `byAssignment`), `AssignmentHours` (`difference`), `GetAssignmentHoursUseCase`, `GET /assignments/{assignmentId}/hours` (en `AssignmentController`, con 401 en la spec), nota en AGENTS.md. Sin migración. `./mvnw clean verify`: 413 unit + 212 IT ok. Sin commit.

## Aprobación (orquestador, 2026-12-07)
- Plan aprobado por delegación del usuario. Defaults aceptados: PUT + If-Match en vez de PATCH; listado semanal sin paginar; empleado inexistente en el body → 404.
- #13 empieza cuando #11 (IsoWeek) esté en develop: se reutiliza, no se duplica.
- Migraciones: al rebasar, renumerar a la siguiente versión libre de develop.
- Pendiente para #16/#17: evitar el ciclo `planning ↔ schedule` (puerto o evento).

## Recibo de revisión — fase 1 (#13)
- Candidato `f73b10342d4e3439` (base `1bff8b6`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes.
- Notas aceptadas: orden 404 tienda/empleado antes que 400 de escala de horas; carrera exists+save cubierta por traducción del unique (409) y FKs (404); 400 antes que 412 igual que stores.
- Pendiente al rebasar sobre #20: resolver conflictos en los adapters JPA de store/employee y extraer el helper `violatesConstraint` (3 copias) a `shared/infrastructure`.
- Fallo previo detectado y separado en #50 (campo "request" en errores de PUT).
- Tests: 284 unit + 117 IT.
- Rebasado sobre `6e5b1e5` (con #20/#23/#12/#25): conflictos en adapters store/employee, EmployeeRepository y spec; helper `ConstraintViolations` extraído a shared (también usado por balance). Re-revisión acotada (sonnet): approved. Candidato `089f4957e7b503e3`. Tests: 324 unit + 146 IT.

## Recibo de revisión — fase 2 (#14)
- Candidato `350036130b868458` (base `631b7ca`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes.
- Corrección única: `findByAssignmentIds` ordenado (asignación, día, inicio, id) con IT de orden y colección vacía; TODO(#15) sobre excluir el propio turno; `parseDay` defensivo. Candidato final `45bed2b58263a958`.
- Notas aceptadas: `assignmentId` en el body del PUT se ignora (inmutable, cubierto por IT); 400 antes que 404 en POST; fin máximo 23:45 (decisión del usuario).
- Tests: 355 unit + 162 IT. Pendiente: rebase sobre develop con #27 (seguridad) y adaptar tests a autenticación.
- Rebasado sobre develop `95b17ad` (incluye #27 seguridad): conflictos solo en spec y AGENTS.md; tests de turnos autenticados (TestTokens/TestJwts, casos 401 y PUT {} de #50); src/main sin cambios fuera de lo revisado; candidato `24cc02f8394f3925`; tests 401 unit + 207 IT.

## Recibo de revisión — fase 3 (#18)
- Candidato `c69bd24af2b0d425` (base `b4f1e8b`), revisión sonnet riesgo low: approved-with-notes, sin bloqueantes.
- Notas aceptadas: `divide(60, 2, UNNECESSARY)` es exacto por la rejilla de 15 min (si se relajara, fallaría en vez de redondear); `PlannedHours.byAssignment` omite asignaciones sin turnos — #19/#21 deben usar `0.00` por defecto (lo recoge su plan).
- Tests: 413 unit + 212 IT.

- 2026-12-08 — Cerrado: todas las issues del documento mergeadas en develop.
