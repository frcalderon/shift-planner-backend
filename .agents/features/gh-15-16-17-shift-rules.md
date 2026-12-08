---
slug: gh-15-16-17-shift-rules
state: closed  # draft | planned | implementing | checking | ready | closed | needs-decision
size: L
risk: medium
plan_approved: yes
base: 54f8796821ec38bf6f1983f99a10b85ab23f63d4
candidate: 85c70c570061dcb7 # hash del candidato congelado (candidate.sh)
tests: pass  # pending | pass | fail
review: approved-with-notes  # pending | approved | approved-with-notes | changes-requested
corrections: 1
---

# Reglas de negocio de turnos (#15 solape, #16 horario de tienda, #17 cambios de horario)

## Objetivo
Cerrar las reglas de validación de turnos sobre el punto de extensión `ShiftRules.check` de #14: sin solapes del mismo
empleado entre tiendas (#15), turnos dentro del horario efectivo de la tienda (#16) y cambios de horario que no dejen turnos
fuera de horas (#17). Una fase, rama y PR por issue, en orden 15 -> 16 -> 17 (cada una contra `develop`).

## Contexto
- Prerrequisito: #14 (turnos) y #27 (seguridad) mergeados en `develop`. Si #14 no está mergeado al empezar, la fase 1 espera.
- `ShiftRules.check(WeeklyAssignment, Shift)` (`planning/application/rule`) lo llaman `CreateShiftUseCase` (id null) y
  `UpdateShiftUseCase` (id del turno; `updated` ya trae la nueva hora). Ahí están `TODO(#15)`, `TODO(#16)`, `TODO(#22)`.
- `shifts` solo tiene `assignment_id`; empleado, tienda y semana están en `weekly_assignments`
  (`store_id`, `employee_id`, `iso_year`, `week_number`; único por tienda+empleado+semana).
- `StoreScheduleResolver.resolve(storeId, IsoWeek)` es la entrada de `schedule` para otros contextos.
- `schedule`: `ReplaceDefaultHoursUseCase`, `ReplaceWeekScheduleUseCase`, `DeleteWeekScheduleUseCase` llevan `TODO(#17)`
  (y `TODO(#22)`, que se conserva).
- ArchUnit `contextsAreFreeOfCycles`: slices `shiftplanner.(*)..`, cuenta CUALQUIER dependencia de clase entre contextos
  (domain, application o infrastructure). Hoy `planning -> schedule` (#16) obliga a que `schedule` no importe ninguna clase de
  `planning`, ni en infraestructura.
- `BusinessRuleViolationException`: extras escalares/UUID/listas de ellos, nunca nulos. No hay `Clock` inyectable en el main.
- Tests: ITs con `@IntegrationTest` + `TestTokens` (`client.mutate().defaultHeaders(tokens.asAdmin())`); slices
  `@WebMvcTest` con `@Import(SecurityConfig.class)` + `TestJwts.admin()`; cada controller con su caso 401 sin token.

## Criterios de aceptación
- [x] #15: solape (mismo empleado, misma semana ISO y dia, todas las tiendas, `[start,end)`) -> 409 `SHIFT_OVERLAP` con id del turno en conflicto.
- [x] #15: tests unitarios de solape, contenido, bordes que se tocan, otro dia, otro empleado y auto-edicion.
- [x] #16: dia cerrado -> 409 `STORE_CLOSED`; fuera de horas -> 409 `SHIFT_OUTSIDE_STORE_HOURS`; tests con horario override y por defecto.
- [x] #17: reducir horas (defecto, override o borrado de override) con turnos en conflicto -> 409 `SCHEDULE_CONFLICTS_WITH_SHIFTS` con la lista; sin conflicto -> 200; ITs.
- [x] `ArchitectureTest` en verde (sin ciclos), `./mvnw verify` en verde, sin `TODO(#15|#16|#17)` restantes.

## Decisiones
| Decisión | Elegido | Alternativa | Por qué |
|---|---|---|---|
| Consulta de solape (#15) | `ShiftRepository.findByEmployeeAndWeek(employeeId, IsoWeek)` con `join weekly_assignments` (JPQL/`@Query` en el repo Spring Data), ordenada `day, start, id`; el solape se evalúa en dominio puro (`start < other.end && other.start < end`, mismo dia, `id != candidate.id`) | Consulta SQL que ya filtre por solape | Dominio testeable sin BD; el volumen por empleado/semana es minimo |
| Concurrencia de altas (#15) | Bloqueo pesimista: nuevo `WeeklyAssignmentRepository.lockByEmployeeAndWeek(employeeId, IsoWeek)` = `select ... where employee_id=? and iso_year=? and week_number=? order by id for no key update`; se llama en `ShiftRules`/caso de uso dentro de la transacción antes de la consulta de solape | (a) Aceptar la carrera; (b) `EXCLUDE USING gist` con `btree_gist` | Serializa solo al mismo empleado y semana, sin migracion ni denormalizar. Orden por id evita deadlocks entre tiendas. En READ COMMITTED la consulta posterior ve lo confirmado. (b) exige copiar employee/año/semana a `shifts` (migracion, sincronia) y su error no trae el id en conflicto; queda como endurecimiento futuro. (a) viola la regla |
| Precedencia en PUT de turnos (#15) | Las reglas (409 solape) se comprueban antes que la versión: un `If-Match` obsoleto cuyas nuevas horas solapan devuelve 409, no 412 | Comprobar la versión primero | `@Version` solo se evalúa al guardar; documentado en la spec |
| Id del conflicto | Primer turno en conflicto por (start, id): propiedad extra `conflictingShiftId` (UUID) | Lista `conflictingShiftIds` | Lo pide el criterio; basta uno |
| Reglas de horario (#16) | `ShiftRules` inyecta `StoreScheduleResolver` (`planning -> schedule`, unidireccional); `resolve(assignment.storeId(), assignment.week())`, busca el `DayHours` del dia; closed -> `StoreClosedException`; `start < opensAt || end > closesAt` -> `ShiftOutsideStoreHoursException` (extras: `opensAt`/`closesAt` como String `HH:mm`, `dayOfWeek` int) | Metodo de dominio en `EffectiveSchedule` | Logica de comparacion como metodo puro `DayHours.contains(start,end)` en `schedule/domain` (testeable), la excepcion es de `planning` |
| Orden de reglas | tienda cerrada/horario (#16) antes que solape (#15) | al reves | Es el error mas explicativo; no bloquea (lock) si el turno ya es invalido. Se fija en la fase 2 reordenando `check` |
| Inversión schedule -> planning (#17) | Puerto en `schedule/domain/repository`: `ScheduledShiftsQuery` (`List<ScheduledShift> findByStore(UUID storeId, IsoWeek from)` y `findByStoreAndWeek(UUID, IsoWeek)`), con `record ScheduledShift(UUID shiftId, IsoWeek week, DayOfWeek day, LocalTime start, LocalTime end)` en `schedule/domain`. Adaptador en `planning/infrastructure/adapter/out/jpa` (`ScheduledShiftsJpaAdapter`, join shifts/weekly_assignments) que implementa el puerto | Evento de dominio | `planning -> schedule` ya existe; la implementacion en planning hace la dependencia de clase solo en esa direccion, `schedule` no importa nada de `planning`: sin ciclo. Es sincrono y transaccional (con eventos no se puede rechazar). Puerto en `domain/repository` por convencion del proyecto (los puertos viven ahi) |
| Detalle del 409 (#17) | `SCHEDULE_CONFLICTS_WITH_SHIFTS` con extra `shiftIds` (lista de UUID) | Lista de objetos (dia, semana, horas) | AGENTS.md exige escalares/listas; los ids bastan para consultar. Mejora posible: añadir listas paralelas |
| Semanas afectadas por el cambio del horario por defecto | Semana ISO actual y futuras sin override propio de esa tienda; se ignoran las pasadas | Todas las semanas con turnos | Cambiar el horario no debe quedar bloqueado para siempre por historico. PENDIENTE (ver preguntas) |
| Semanas afectadas al reemplazar/borrar override | Solo esa semana; con borrado se valida contra el horario por defecto; el reemplazo valida contra el nuevo | n/a | Es lo que dice la issue |
| Reloj | Bean `Clock` en `shared/infrastructure/config`, inyectado en `ReplaceDefaultHoursUseCase` | `LocalDate.now()` | Tests deterministas |
| Hook #22 | Se deja el `TODO(#22)`; el filtro de semanas afectadas queda en un metodo privado unico para que #22 añada "semana cerrada ignorada/rechazada" | — | Evita retocar la logica dos veces |

## Plan
### Fase 1 — #15 solape (rama `feature/GH-15-shift-overlap`)
- Riesgo: medium (concurrencia, nuevo 409)
- Ficheros previstos: `planning/domain/exception/ShiftOverlapException`; `planning/application/rule/ShiftRules` (y/o `ShiftOverlapRule` puro); `ShiftRepository` + `ShiftJpaAdapter` + `ShiftJpaRepository` (`findByEmployeeAndWeek`); `WeeklyAssignmentRepository` + adaptador JPA (`lockByEmployeeAndWeek`, `@Lock(PESSIMISTIC_WRITE)` o query nativa `for no key update`); `PlanningExceptionHandler` (si hace falta); spec OpenAPI (respuesta 409 y propiedad `conflictingShiftId`) en `shift-planner-api.yaml`; quitar `TODO(#15)`.
- Tests: unitario de la regla (solape, contenido, bordes que se tocan 10-14/14-18, otro dia, otro empleado, auto-edicion, otra tienda del mismo empleado); `ShiftUseCasesTest` (la regla se invoca en alta/edicion); `ShiftJpaAdapterIT` (consulta cruzando tiendas, orden); `ShiftApiIT` con `TestTokens` (409 con `code` y `conflictingShiftId`, 201 con bordes que se tocan, PUT sin chocar consigo mismo); IT de concurrencia: N altas solapadas en paralelo -> exactamente 1 creada, el resto 409; `ShiftControllerTest` slice con `TestJwts`.
- [x] Excepcion + regla + consulta + bloqueo
- [x] Spec OpenAPI actualizada y regenerada
- [x] Tests unitarios, IT y de concurrencia en verde; `ArchitectureTest` en verde
- Hecho: `./mvnw verify` verde, PR contra `develop` con `Closes #15`.

### Fase 2 — #16 horario de la tienda (rama `feature/GH-16-shift-store-hours`)
- Riesgo: low-medium (dependencia planning -> schedule, orden de reglas)
- Ficheros previstos: `schedule/domain/DayHours` (`contains`) y/o `WeeklyHours` (busqueda por dia, si no existe); `planning/domain/exception/StoreClosedException`, `ShiftOutsideStoreHoursException`; `ShiftRules` (inyecta `StoreScheduleResolver`); spec OpenAPI (409 nuevos); quitar `TODO(#16)`.
- Tests: unitarios con `EffectiveSchedule` override y DEFAULT (cerrado, antes de apertura, despues de cierre, bordes exactos permitidos, sin horario por defecto = todo cerrado -> `STORE_CLOSED`); `DayHoursTest`; `ShiftApiIT` con horarios reales (override gana al defecto); caso de uso con mocks; ITs previos de #14 se adaptan sembrando horario.
- [x] Reglas y excepciones
- [x] Ajustar fixtures de ITs/slices existentes a un horario valido
- [x] Spec OpenAPI actualizada
- Hecho: `./mvnw verify` verde, ArchUnit verde, PR con `Closes #16`.

### Fase 3 — #17 cambios de horario con turnos (rama `feature/GH-17-schedule-change-guard`)
- Riesgo: medium (inversion de dependencias, contrato nuevo de 409 en 3 endpoints PUT/DELETE)
- Ficheros previstos: `schedule/domain/ScheduledShift`, `schedule/domain/repository/ScheduledShiftsQuery`, `schedule/domain/exception/ScheduleConflictsWithShiftsException`; `schedule/application/service/ScheduleChangeGuard` (valida lista de turnos contra `WeeklyHours`, reutiliza `DayHours.contains`); `StoreScheduleRepository` (nuevo `findOverrideWeeks(storeId, from)`); los tres usecases de `schedule` (quitar `TODO(#17)`, conservar `TODO(#22)`); `planning/infrastructure/adapter/out/jpa/ScheduledShiftsJpaAdapter` (+ metodo en `ShiftJpaRepository`); `Clock`; `ScheduleExceptionHandler` si hace falta; spec OpenAPI (409 en los 3 endpoints).
- Tests: unitario del guard (sin turnos, turnos dentro, fuera, dia pasado a cerrado, borde exacto); usecases con puerto mockeado; `ScheduledShiftsJpaAdapterIT`; ITs de API con `TestTokens` (reducir defecto con conflicto -> 409 y `shiftIds`, sin conflicto -> 200, defecto no afecta semanas con override ni pasadas, reemplazar override, borrar override con conflicto contra el defecto); `ArchitectureTest` demuestra que no hay ciclo.
- [x] Puerto en schedule + adaptador en planning
- [x] Guard y uso en los tres casos de uso
- [x] Clock y filtro de semanas afectadas
- [x] Spec OpenAPI actualizada; ITs en verde
- Hecho: `./mvnw verify` verde, ArchUnit verde, sin `TODO(#17)`, PR con `Closes #17`.

## Riesgos transversales
- Cambio de contrato: tres nuevos 409 en turnos y tres endpoints de schedule; actualizar la spec (API First). Fase 2 puede romper fixtures de ITs de #14 (turnos creados sin horario).
- Concurrencia (#15): el bloqueo cubre altas y ediciones sobre el mismo empleado y semana; editar un turno cambia de dia pero no de asignacion. Un turno nuevo no cambia el horario, y viceversa: la carrera entre #16/#17 (guardar turno mientras se reduce horario) queda sin cubrir en esta fase; ventana pequeña, se acepta y se documenta (posible `FOR SHARE` sobre filas de horario despues).
- Rendimiento: consulta por tienda y semanas futuras para el horario por defecto; indice `ix_weekly_assignments_employee` ya existe; añadir indice `(iso_year, week_number)`/`(store_id, ...)` solo si el plan lo requiere (el unico existente cubre store+empleado+semana).
- Sin migracion de BD en el plan recomendado. Si se opta por la restriccion `btree_gist`, habria migracion con denormalizacion.
- Seguridad: sin cambios de roles; los tests siguen el patron `TestTokens`/`TestJwts`.

## Recibo de revisión
(pendiente)

## Registro
- 2026-12-07 — creado y planificado (plan_approved: no)
- 2026-12-07 — fase 1 (#15 solape) implementada en `feature/GH-15-shift-overlap`; `./mvnw clean verify` verde (sin commit)
- 2026-12-07 — corrección acotada de la revisión de #15 (timeout en IT de concurrencia, ejemplo ConflictProblem, precedencia 409/412 en PUT)

## Decisiones del usuario (2026-12-07)
- #17: al cambiar el horario por defecto solo se comprueban la semana ISO actual y las futuras (las pasadas no bloquean).
- #17: el 409 `SCHEDULE_CONFLICTS_WITH_SHIFTS` lleva solo `shiftIds` (lista de UUID).
- Plan aprobado por el orquestador. Arranque de la fase 1 cuando #14 esté en develop (tras #27).

## Recibo de revisión — fase 1 (#15)
- Candidato `7cfcbbc267f1216c` (base `b4f1e8b`), revisión opus riesgo medium-high: approved-with-notes, sin bloqueantes. Bloqueo confirmado: misma transacción, antes de la lectura, snapshot nuevo tras la espera, orden por id sin ciclos, compatible con FOR KEY SHARE de las FK.
- Corrección única: timeout de 30 s en `ShiftOverlapConcurrencyIT`; ejemplo `ConflictProblem` con el detail real e `id`; precedencia 409 antes que 412 documentada en el PUT. Candidato final `3b93d6a1fe66e13a`.
- Tests: 414 unit + 212 IT (el IT de concurrencia falla sin el bloqueo).
- Rebasado sobre develop `8c8d1de` (#18): conflictos none; candidato `4a0df6ec451dc0ef`; tests 426 unit + 217 IT.
- 2026-12-07 — fase 2 (#16 horario de tienda) implementada en `feature/GH-16-shift-store-hours`; `./mvnw clean verify` verde (sin commit). Una sola respuesta 409 `ShiftRuleViolation` (STORE_CLOSED, SHIFT_OUTSIDE_STORE_HOURS, SHIFT_OVERLAP) porque OpenAPI admite una referencia por codigo de estado.

## Recibo de revisión — fase 2 (#16)
- Candidato `11f09ecaea58d25e` (base `bd8a777`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes; sin corrección.
- Verificado: resolver con tienda y semana de la asignación (override > default > cerrado), bordes inclusivos, horario antes que solape (sin bloqueo si falla), extras escalares, renombre `ShiftOverlap` → `ShiftRuleViolation` sin impacto en el wire format.
- El revisor dudó de que existiera la regla de ciclos: el orquestador comprobó `contextsAreFreeOfCycles` en `ArchitectureTest`; bordes cubiertos en `ShiftApiIT.closedDayAndOutsideHoursAreRejectedAndEdgesAreAllowed`.
- Tests: 434 unit + 220 IT. Pendiente al rebasar sobre #19: abrir las tiendas en los fixtures de `WeekOverviewApiIT`.
- Rebasado sobre develop `ba48222` (#19): conflictos none; fixtures adaptados WeekOverviewApiIT; candidato `6532b8aa971a4c40`; tests 448 unit + 226 IT.
- 2026-12-07 — fase 3 (#17 cambios de horario) implementada en `feature/GH-17-schedule-change-guard`; `./mvnw clean verify` verde (sin commit). Adaptaciones al estado de develop: `ScheduleChangeGuard` usa `WeekLockGuard.closedWeeks` y el `Clock`; `StoreScheduleRepository.findOverrideWeeksFrom` excluye semanas con override; el borrado de override comprueba la existencia (404) antes del conflicto; respuestas 409 `ScheduleConflictsWithShifts` y `WeekScheduleConflict` (WEEK_CLOSED + conflicto).
- 2026-12-07 — corrección acotada de la revisión de #17: tests de frontera ISO (2026-12-31 y 2027-01-01), migración V10 con índice `ix_weekly_assignments_store_week`, Javadoc de `ScheduleChangeGuard` eliminado, carga completa de turnos futuros anotada en AGENTS.md; candidato `d831de5d2476f4bf`; tests 489 unit + 274 IT.

## Recibo de revisión — fase 3 (#17)
- Candidato `87bb30d3b9389d60` (base `a67bd40`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes. Verificado: semana actual desde `Clock` (año ISO), comparación de tuplas (año, semana) en ambas consultas, semanas pasadas nunca leídas, overrides y semanas cerradas excluidos, orden 404 → WEEK_CLOSED → 404 sin override → conflicto, puerto en schedule y adaptador en planning sin ciclos.
- Corrección única: test en la frontera ISO (2026-12-31 y 2027-01-01 → 2026-W53); V10 índice `weekly_assignments(store_id, iso_year, week_number)`; Javadoc eliminado; nota en AGENTS.md sobre la carga de turnos futuros. Candidato final `d831de5d2476f4bf`.
- Tests: 489 unit + 274 IT. Pendiente: rebase sobre #45 antes del merge.
- Rebasado sobre develop `54f8796` (#45): overlap `AGENTS.md` (solo adiciones: 2 líneas, 0 borradas; conflicto resuelto conservando ambos lados); candidato `85c70c570061dcb7`; tests 502 unit + 278 IT (780 total).

- 2026-12-08 — Cerrado: todas las issues del documento mergeadas en develop.
