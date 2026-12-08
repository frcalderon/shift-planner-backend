---
slug: gh-19-21-22-week-closure
state: closed  # draft | planned | implementing | checking | ready | closed | needs-decision
size: L
risk: high              # cierre irreversible que mueve saldos + concurrencia cierre/edicion
plan_approved: yes
base: 2bae907344120ecca2ac28511dbc42488946d0b0
candidate: 370332d545d2aa42 # hash del candidato congelado (candidate.sh)
tests: pass  # pending | pass | fail
review: approved-with-notes  # pending | approved | approved-with-notes | changes-requested
corrections: 1
---

# GH-19/21/22 — Vista semanal, cierre de semana y bloqueo de semanas cerradas

## Objetivo
Dar al frontend la semana completa de una tienda en una llamada (#19), consolidar la semana convirtiendo
`planned − contracted` de cada asignacion en movimientos de saldo `WEEK_CLOSURE` de forma atomica e idempotente (#21) y
bloquear cualquier cambio de turnos, asignaciones u override de horario de una semana cerrada (#22). Tres fases/PRs
contra `develop`, en orden 19 → 21 → 22, ramas `feature/GH-<n>-<slug>`. #45 (email al cerrar) queda preparado via evento.

## Contexto
- Base `be23e35`. Migraciones en develop: V1–V7 (V6 balance, V7 `weekly_assignments`). #14 aporta V8 (`shifts`). Este
  plan usa **V9** (provisional, renumerar al rebasar).
- Dependencias previas que deben estar en develop antes de cada fase: #14 (turnos, `ShiftRepository.findByAssignmentIds`
  ordenado, `ShiftRules`), #18 (`PlannedHours`, `AssignmentHours` en `planning/domain`, `GET /assignments/{id}/hours`),
  #27 (seguridad: `CurrentUserProvider`, `TestTokens` en ITs, `TestJwts` + `@Import(SecurityConfig)` en slices, caso
  401 por controller). #15–#17 se planifican en paralelo (ver riesgos).
- Reutilizables:
  - `schedule/application/service/StoreScheduleResolver.resolve(storeId, IsoWeek)` → `EffectiveSchedule(week, source, hours)`
    (no comprueba tienda). Schema `EffectiveScheduleResponse` ya existe en la spec.
  - `planning/application/usecase/ListWeekAssignmentsUseCase` (asignaciones + nombres en lote, orden nombre/id).
  - `balance/application/usecase/ApplyBalanceMovementUseCase.apply(BalanceMovement)` (`@Transactional` REQUIRED: se une a
    la transaccion del llamante; inserta movimiento + incremento atomico de `current_balance`).
  - `balance/domain/BalanceMovement`: para `WEEK_CLOSURE` exige `year`, `weekNumber` 1–53 y `storeId`, pero **no** valida la
    semana ISO real (p. ej. W53 en anio de 52) — se corrige en #21.
  - `shared/domain/IsoWeek` (`monday()`, `of(LocalDate)`), `BusinessRuleViolationException` (409 automatico via
    `ApiExceptionHandler` en cualquier handler de contexto), `ConstraintViolations.isViolationOf`, bean `ZoneId`
    (`TimeZoneConfig`, `Europe/Madrid`).
  - TODOs existentes: `ReplaceWeekScheduleUseCase`/`DeleteWeekScheduleUseCase` (`TODO(#22)`), `ShiftRules.check`
    (`TODO(#22)`), `DeleteShift/DeleteAssignment/UpdateAssignment` (`TODO(#22)` segun el plan de #14).
- Rutas afectadas por #22: `POST/GET /stores/{storeId}/weeks/{year}/{week}/assignments`, `PUT/DELETE /assignments/{id}`,
  `POST /shifts`, `PUT/DELETE /shifts/{id}`, `PUT/DELETE /stores/{storeId}/schedules/{year}/{week}`. No afectadas:
  `PUT /stores/{storeId}/default-hours`.
- `ArchitectureTest`: slices `com.frcalderon.shiftplanner.(*)..` sin ciclos (`shared` cuenta como slice), dominio sin
  Spring/JPA, `adapter.in` no usa `domain.repository`.

## Criterios de aceptacion
- [ ] (#19) `GET /stores/{storeId}/weeks/{year}/{week}` → 200 con horario efectivo (7 dias + `source`), asignaciones
      (orden nombre, id) cada una con sus turnos (dia, inicio), `contractedHours`, `plannedHours`, `difference`,
      `daysWorked`, `daysOff`; totales planificados por dia (7 entradas siempre) y de semana; `closed` (+ `closedAt`,
      `closedBy` desde #21). Semana invalida → 400 (antes que 404), tienda inexistente → 404, semana sin asignaciones → 200
      con totales `0.00`.
- [ ] (#19) Numero de sentencias SQL constante respecto al numero de asignaciones (sin N+1), verificado en IT.
- [ ] (#19) IT con semana de 3 empleados (uno con turno partido) comprueba todos los totales.
- [ ] (#21) `POST /stores/{storeId}/weeks/{year}/{week}/close` → 201 con la clausura y los movimientos creados; un
      `WEEK_CLOSURE` por asignacion con diferencia ≠ 0 (signo: positivo = la empresa debe horas); saldos actualizados
      para exceso, defecto y exacto (sin movimiento).
- [ ] (#21) Semana ya cerrada → 409 `WEEK_ALREADY_CLOSED`, tambien con dos cierres concurrentes (uno gana, el otro 409, sin
      movimientos duplicados).
- [ ] (#21) Si algo falla a mitad, no persiste nada (ni movimientos, ni saldos, ni clausura) — IT.
- [ ] (#21) Se publica `WeekClosedEvent` que solo llega a listeners `AFTER_COMMIT` cuando el cierre confirma.
- [ ] (#22) Crear/editar/borrar turnos, crear/editar/borrar asignaciones y reemplazar/borrar override de semana cerrada →
      409 `WEEK_CLOSED` (un IT por operacion); cambiar `default-hours` sigue permitido.
- [ ] (#22) Una edicion concurrente con el cierre o entra antes y se consolida, o se rechaza con 409 (nunca queda una
      edicion sin consolidar en una semana cerrada) — IT.
- [ ] `ArchitectureTest` verde, spec valida (`ApiDocumentationIT`), `./mvnw verify` verde por fase.

## Decisiones
| Decision | Elegido | Alternativa | Por que |
|---|---|---|---|
| D1 Contexto propietario | Contexto nuevo **`week`** (vista semanal + `WeekClosure` + cierre). Dependencias `week → store, schedule, planning, balance` (y `employee` transitivo); nadie depende de `week` | Read-model en `planning` | El cierre necesita `planning` (horas) y `balance`; si la vista o el cierre vivieran en `planning`, el flag `closed` y el bloqueo (#22) obligarian a `planning ↔ closure` (ciclo). `week` como hoja del grafo no crea ciclos |
| D2 Datos de planificacion en lote | Caso de uso nuevo en `planning`: `GetWeekPlanUseCase.get(storeId, IsoWeek)` → `List<WeekPlanEntry(WeeklyAssignment, employeeName, List<Shift>, AssignmentHours)>` con 3 consultas (asignaciones, empleados por id, `findByAssignmentIds`), reutilizando `PlannedHours.byAssignment`. No comprueba tienda (como `StoreScheduleResolver`) | Que `week` use los repositorios de `planning` | Convencion: entre contextos solo casos de uso/servicios. Lo reutilizan #19, #21 y #45 |
| D3 Modelo de la vista | `week/domain/WeekOverview` (record puro) construido desde `EffectiveSchedule`, entradas de D2 y `Optional<WeekClosure>`: totales por dia (`PlannedHours` de los turnos de ese dia), totales de semana (`plannedHours`, `contractedHours`, `difference`), `daysWorked` = dias distintos con ≥1 turno, `daysOff` = 7 − `daysWorked` | Calcular en el controller/mapper | Calculo testeable en unit; los totales se derivan de minutos (exactos), no sumando `BigDecimal` redondeados |
| D4 Contrato de la vista | `WeekOverviewResponse {storeId, year, week, startDate, endDate, schedule: EffectiveScheduleResponse, assignments: [{id, employeeId, employeeName, contractedHours, plannedHours, difference, daysWorked, daysOff, version, shifts: [ShiftResponse]}], totals: {days: [{dayOfWeek, plannedHours}] x7, plannedHours, contractedHours, difference}, closed, closedAt?, closedBy?}`. En #19 `closed=false` y `closedAt/closedBy` ausentes; #21 los rellena | Anadir `closed` solo en #21 | Reutiliza schemas existentes; el contrato no cambia entre fases (el front lo programa una vez) |
| D5 Consistencia de lectura | `GetWeekOverviewUseCase` `@Transactional(readOnly = true, isolation = REPEATABLE_READ)` | READ COMMITTED por defecto | Snapshot unico: las ~7 consultas ven el mismo estado (sin turnos de asignaciones que aun no se ven). Coste nulo en PostgreSQL para lectura |
| D6 `WeekClosure` | Record `WeekClosure(UUID id, UUID storeId, IsoWeek week, Instant closedAt, String closedBy)`; tabla `week_closures (id uuid pk, store_id fk stores on delete cascade, iso_year int, week_number smallint check 1–53, closed_at timestamptz not null, closed_by varchar(100) not null, unique uq_week_closures_store_week)`; entidad `@Immutable`, sin `version`; `closedAt/closedBy` con `@CreatedDate/@CreatedBy` (AuditorAware → username del token) | `closed_by` nullable como dice la issue; FK `no action` | Coherente con la auditoria del proyecto (siempre hay usuario autenticado; `"system"` en procesos internos). Cascade: borrar una tienda sin asignaciones ni movimientos (ya bloqueados por sus FKs) no debe fallar por una clausura vacia |
| D7 Concurrencia cierre/cierre y cierre/edicion | **Advisory lock transaccional por (tienda, semana)**: el cierre toma `pg_advisory_xact_lock(k)` (exclusivo) como primera sentencia tras validar tienda; cada edicion toma `pg_advisory_xact_lock_shared(k)` y despues comprueba `exists week_closures` (D10). `k = hashtextextended('week:' || store_id || ':' || iso_year || ':' || week_number, 0)`, calculado en un unico sitio del adaptador de `week`. Respaldo: unique de `week_closures` traducido a `WeekAlreadyClosedException` | `SELECT ... FOR SHARE` sobre `week_closures`; `FOR UPDATE` de la fila de `stores`; `SERIALIZABLE` | `FOR SHARE` no bloquea nada cuando la fila no existe (el caso normal: semana abierta), asi que no evita la carrera. Bloquear `stores` serializa todas las semanas de la tienda y choca con su `@Version`. `SERIALIZABLE` exige reintentos. El advisory lock compartido deja editar en paralelo y solo serializa contra el cierre; colisiones de hash solo causan esperas, nunca errores. Orden fijo (advisory primero, luego filas) → sin deadlocks |
| D8 Transaccion del cierre | `CloseWeekUseCase.close(storeId, IsoWeek)` `@Transactional`: `GetStoreUseCase` (404) → lock exclusivo → `exists` → 409 `WEEK_ALREADY_CLOSED` → `GetWeekPlanUseCase` → por cada entrada con `difference ≠ 0` `ApplyBalanceMovementUseCase.apply(WEEK_CLOSURE, hours = difference, storeId, year, week, reason "Week closure YYYY-Www")` → `save(WeekClosure)` (`saveAndFlush`) → publicar evento. Todo en una transaccion (REQUIRED) | Calcular fuera y aplicar en otra transaccion | Requisito de atomicidad; leer el plan tras el lock garantiza que lo consolidado es lo ultimo confirmado |
| D9 Idempotencia | Unique de `week_closures` + lock (D7) + **indice unico parcial** `uq_balance_movements_week_closure (employee_id, store_id, year, week_number) where type = 'WEEK_CLOSURE'` en V9 | Solo la unique de clausura | Defensa en profundidad: aunque un fallo de logica se saltara la clausura, la BD impide consolidar dos veces al mismo empleado. Seguro: hoy no hay filas `WEEK_CLOSURE` |
| D10 Validacion `WEEK_CLOSURE` | En `BalanceMovement`, para `WEEK_CLOSURE` construir `new IsoWeek(year, weekNumber)` y reetiquetar el error a `InvalidBalanceMovementException("weekNumber"/"year", "InvalidIsoWeek")` | Cambiar el record a `IsoWeek` | Cambio minimo en `balance`, sin tocar entidad ni mapper; la regla vive en el dominio |
| D11 Respuesta del cierre | `201` sin `Location`, `WeekClosureResponse {storeId, year, week, closedAt, closedBy, movements: [BalanceMovementResponse]}` (lista vacia si todo cuadra) | Array desnudo de movimientos (texto literal de la issue) | Objeto extensible que incluye la lista pedida; reutiliza el schema de movimiento existente |
| D12 Evento para #45 | `week/domain/event/WeekClosedEvent(UUID closureId, UUID storeId, IsoWeek week, List<Entry(UUID assignmentId, UUID employeeId, UUID movementId /*null si diferencia 0*/)>)` publicado con `ApplicationEventPublisher` dentro de la transaccion; #45 lo consumira con `@TransactionalEventListener(AFTER_COMMIT)` + `@Async` | Outbox en BD | #45 acepta perder un email (fallo de correo no afecta al cierre); outbox seria sobreingenieria ahora. Incluye empleados con diferencia 0 porque #45 envia email a todos los asignados |
| D13 Puerto de bloqueo (#22) | Interfaz `shared/domain/WeekLockGuard` (Java puro): `void ensureOpen(UUID storeId, IsoWeek week)` (toma el lock compartido de D7 y lanza `WeekClosedException`) y `Set<IsoWeek> closedWeeks(UUID storeId, Collection<IsoWeek> weeks)` (sin lock, para #17). `shared/domain/exception/WeekClosedException extends BusinessRuleViolationException` (`WEEK_CLOSED`, props `storeId`, `year`, `week`). Implementacion en `week/infrastructure/adapter/out/jpa/WeekLockGuardJpaAdapter` con `@Transactional(propagation = MANDATORY)` | Puerto propio en cada contexto (`planning`, `schedule`) implementado por `week`; evento de dominio | `planning` y `schedule` solo dependen de `shared` → sin ciclos. Al ser `BusinessRuleViolationException` compartida, todos los handlers de contexto ya la traducen a 409 sin codigo extra. `MANDATORY` asegura que el lock vive en la transaccion de la edicion |
| D14 Donde se invoca el guard | Primera accion tras cargar el recurso (para conocer tienda/semana) y antes de cualquier escritura: `ShiftRules.check` (alta/edicion de turno), `DeleteShiftUseCase` (via asignacion del turno), `Create/Update/DeleteAssignmentUseCase`, `Replace/DeleteWeekScheduleUseCase`. Orden de errores: 400 de validacion → 404 → 409 `WEEK_CLOSED` → 412 version | Comprobar al final | Un unico orden predecible; la version obsoleta en semana cerrada responde `WEEK_CLOSED` (el cliente no debe reintentar) |
| D15 #17 y semanas cerradas | `default-hours` no se bloquea; el chequeo de conflictos de #17 excluye las semanas de `WeekLockGuard.closedWeeks`. Si #17 llega antes que #22, #22 anade el filtro; si llega despues, #17 lo usa | Bloquear cambios de default con semanas cerradas | Requisito literal de la issue |
| D16 Seguridad | Ambos endpoints autenticados (cualquier rol); `// TODO(#28): ADMIN only` en el cierre | Restringir ya | Roles llegan en #28 |
| D17 Cerrar semanas no terminadas | **PENDIENTE (producto)**. Recomendado: rechazar si hoy (zona `app.timezone`) ≤ domingo de la semana → 409 `WEEK_NOT_ENDED` | Permitir cerrar cualquier semana | No hay reapertura (fuera de alcance de #22): un cierre por error de la semana en curso es irreversible |
| D18 Horario de semana cerrada si cambian los defaults | **PENDIENTE (producto)**. Recomendado: aceptar la deriva (la vista de una semana cerrada sin override muestra los defaults actuales; turnos y saldos no cambian) | Congelar el horario al cerrar (materializar override o guardar snapshot en `week_closures`) | La issue permite cambiar defaults y pide que #17 ignore semanas cerradas, lo que sugiere que el horario historico no importa; congelarlo anade migracion y logica |
| D19 Cerrar semana sin asignaciones | Permitido: 201 con `movements: []` y la semana queda bloqueada | 409 | Default razonable; confirma que la semana se reviso |

## Plan

### Fase 1 — GH-19: vista semanal de la tienda
Rama `feature/GH-19-week-overview`, desde develop con #14, #18 y #27 mergeadas. Sin migracion.
- Riesgo: low-medium (contexto nuevo, contrato publico, rendimiento)
- Ficheros previstos (bajo `src/main/java/com/frcalderon/shiftplanner/`):
  - `planning/domain/WeekPlanEntry.java`; `planning/application/usecase/GetWeekPlanUseCase.java` (D2)
  - `week/domain/WeekOverview.java` (+ records anidados de totales); `week/application/usecase/GetWeekOverviewUseCase.java` (D5)
  - `week/infrastructure/adapter/in/rest/{WeekController, WeekRestMapper, WeekExceptionHandler}.java` (`@Order(CONTEXT_ORDER)`; mapper reutiliza el formato `HH:mm` de schedule/planning)
  - Spec: tag `Weeks`, `GET /stores/{storeId}/weeks/{year}/{week}`, schemas `WeekOverviewResponse`, `WeekAssignmentOverview`, `WeekTotals`, `DayTotal` (+ ejemplo), con `closed/closedAt/closedBy` (D4)
  - `AGENTS.md`: contexto `week` y su regla de dependencias; `GetWeekPlanUseCase` como entrada de lote de `planning`
- Tests que la demuestran:
  - `WeekOverviewTest`: totales por dia/semana, turno partido, `daysWorked`/`daysOff`, semana vacia (`0.00`, 7 dias), escala 2
  - `GetWeekPlanUseCaseTest`, `GetWeekOverviewUseCaseTest` (Mockito: 404 tienda, orden de llamadas, sin asignaciones no consulta turnos)
  - `WeekControllerTest` (`@WebMvcTest` + `TestJwts`): 200, 400 semana invalida, 404, 401 sin token
  - `WeekOverviewApiIT` (`@IntegrationTest`, `TestTokens`): 3 empleados, uno con turno partido (`09:00–13:00` + `17:00–21:00`), otro con cuartos (`09:45–14:00`), override de horario → comprueba todos los totales, `source`, orden; asignacion de otra tienda/semana no aparece; contador de sentencias (Hibernate `Statistics` o `datasource-proxy` de test) igual con 3 y con 10 asignaciones
- [x] `GetWeekPlanUseCase` en lote
- [x] Dominio `WeekOverview` + caso de uso
- [x] Controller, mapper, handler y spec
- [x] `AGENTS.md`
- [x] `./mvnw verify` verde. Hecho cuando: criterios #19 verificados; PR con `Closes #19`

### Fase 2 — GH-21: cierre (consolidacion) de semana
Rama `feature/GH-21-week-closure`, desde develop con la fase 1 mergeada.
- Riesgo: high (irreversible, mueve saldos, migracion, concurrencia)
- Ficheros previstos:
  - `src/main/resources/db/migration/V9__create_week_closures.sql` (D6 + indice parcial D9; renumerar al rebasar)
  - `week/domain/{WeekClosure, event/WeekClosedEvent}.java`; `week/domain/exception/WeekAlreadyClosedException.java` (`WEEK_ALREADY_CLOSED`, props `storeId`, `year`, `week`); (`WeekNotEndedException` si se aprueba D17)
  - `week/domain/repository/WeekClosureRepository.java` (`lockExclusive(storeId, week)`, `find(storeId, week)`, `save`)
  - `week/application/usecase/CloseWeekUseCase.java` (D8, D12, `TODO(#28)`); `GetWeekOverviewUseCase` lee la clausura
  - `week/infrastructure/adapter/out/jpa/{WeekClosureJpaEntity, WeekClosureJpaRepository, WeekClosureJpaMapper, WeekClosureJpaAdapter, WeekLocks}.java` (`WeekLocks`: SQL nativo del advisory lock y de la clave; traduccion de `uq_week_closures_store_week` con `ConstraintViolations`)
  - `balance/domain/BalanceMovement.java` (D10) + test
  - `WeekController`/`WeekRestMapper`/spec: `POST .../close` → 201 `WeekClosureResponse`, 409 documentado
  - `AGENTS.md`: convencion de signo, lock por semana, evento para #45
- Tests que la demuestran:
  - `BalanceMovementTest`: `WEEK_CLOSURE` con W53 en anio de 52 → `InvalidIsoWeek`
  - `CloseWeekUseCaseTest` (Mockito): orden lock → exists → plan → movimientos → save → evento; diferencia 0 sin movimiento; signo; 409 si existe
  - `WeekControllerTest`: 201, 409 `WEEK_ALREADY_CLOSED`, 404, 400, 401
  - `WeekClosureApiIT`: exceso (+), defecto (−) y exacto (sin movimiento) → `currentBalance` de cada empleado y `GET /employees/{id}/balance/movements` con `WEEK_CLOSURE` y `createdBy`/`closedBy` del admin; segundo cierre 409; vista semanal pasa a `closed=true` con `closedAt/closedBy`; semana sin asignaciones 201 `[]`
  - `WeekClosureRollbackIT`: `@MockitoSpyBean WeekClosureRepository` que falla en `save` tras aplicar movimientos → 500 y ningun movimiento, saldo ni clausura persistidos
  - `WeekClosureConcurrencyIT`: N hilos cierran la misma semana → exactamente un 201, resto 409, movimientos una sola vez
  - Evento: listener de test `@TransactionalEventListener(AFTER_COMMIT)` lo recibe una vez en el exito y nunca en 409/rollback
- [x] Migracion + persistencia + lock
- [x] Validacion `IsoWeek` en `BalanceMovement`
- [x] Caso de uso, evento, endpoint, spec
- [x] Vista semanal con `closed/closedAt/closedBy`
- [x] `./mvnw verify` verde. Hecho cuando: criterios #21 verificados; PR con `Closes #21`

### Fase 3 — GH-22: bloqueo de semanas cerradas
Rama `feature/GH-22-lock-closed-weeks`, desde develop con la fase 2 mergeada (y #15–#17 si ya estan). Sin migracion.
- Riesgo: medium (toca casos de uso de `planning` y `schedule`, concurrencia)
- Ficheros previstos:
  - `shared/domain/WeekLockGuard.java`, `shared/domain/exception/WeekClosedException.java` (D13)
  - `week/infrastructure/adapter/out/jpa/WeekLockGuardJpaAdapter.java` (reusa `WeekLocks`)
  - `planning/application/rule/ShiftRules.java` (sustituye `TODO(#22)`), `planning/application/usecase/{DeleteShiftUseCase, CreateAssignmentUseCase, UpdateAssignmentUseCase, DeleteAssignmentUseCase}.java`
  - `schedule/application/usecase/{ReplaceWeekScheduleUseCase, DeleteWeekScheduleUseCase}.java`; chequeo de #17 filtrando `closedWeeks` (D15) si ya existe
  - Spec: respuesta 409 `WEEK_CLOSED` documentada en las 8 operaciones
  - `AGENTS.md`: regla "toda mutacion de datos de una semana llama a `WeekLockGuard.ensureOpen` antes de escribir"
- Tests que la demuestran:
  - Unit de cada caso de uso: guard invocado con tienda/semana correctas y antes de `save`/`delete`; 409 propagado
  - `@WebMvcTest` de `AssignmentController`, `ShiftController`, `WeekScheduleController`: 409 `WEEK_CLOSED` con `code` y props
  - `ClosedWeekLockApiIT`: tras cerrar, cada una de las 8 operaciones → 409 y datos intactos; la misma operacion en otra semana o tienda → OK; `PUT default-hours` → 200
  - `WeekLockConcurrencyIT`: transaccion A (TransactionTemplate) llama `ensureOpen` y queda abierta; el cierre en otro hilo espera (latch/timeout) hasta que A confirma e incluye su cambio; e inversa: edicion tras cierre confirmado → 409
  - `ArchitectureTest` verde (`planning`/`schedule` no importan `week`)
- [x] Puerto + excepcion compartidos + adaptador en `week`
- [x] Guard en las 8 operaciones (+ filtro #17)
- [x] Spec + ITs por operacion
- [x] `./mvnw verify` verde. Hecho cuando: criterios #22 verificados; PR con `Closes #22`

## Riesgos transversales
- **Migracion** (V9, medium): tabla nueva vacia + indice unico parcial sobre `balance_movements` (sin filas `WEEK_CLOSURE`
  hoy, creacion segura). Renumerar al rebasar tras #14 (V8) y cualquier migracion de #15–#17.
- **Contrato de API** (medium): dos endpoints nuevos y 409 `WEEK_CLOSED` en 8 operaciones existentes (aditivo). D4 fija
  el contrato de la vista desde #19 para no cambiarlo en #21.
- **Concurrencia** (high): D7. El guard debe ser la primera escritura/lock de la transaccion de edicion; Hibernate hace
  auto-flush antes de SQL nativo, asi que no debe haber cambios pendientes antes de `ensureOpen` (lo cubre D14). El
  cierre llama a `ApplyBalanceMovementUseCase` por empleado (3 sentencias c/u): aceptable para una plantilla de tienda;
  bloquea filas de `employees`, que un ajuste manual concurrente espera sin deadlock (sin advisory lock en balance).
- **Ciclos**: `week` es hoja; `shared` solo aloja la interfaz y la excepcion. #17 tiene su propio riesgo `schedule ↔ planning`
  (fuera de este plan) y puede seguir el mismo patron de puerto en `shared`.
- **Coordinacion con #15–#17**: comparten `ShiftRules` y los casos de uso de schedule; conflicto de rebase esperado pero
  aditivo. El orden de errores (400 → 404 → 409 `WEEK_CLOSED` → reglas de #15/#16 → 412) debe acordarse con ese plan:
  recomendado comprobar el bloqueo antes que solapes/horario.
- **Seguridad**: el cierre deberia ser ADMIN (#28); hasta entonces cualquier usuario autenticado puede cerrar (irreversible).
- **Rendimiento**: vista con numero constante de consultas; indices existentes (`ix_shifts_assignment`, unique de
  asignaciones por tienda/semana) cubren las lecturas.
- **Compatibilidad**: el evento `WeekClosedEvent` es interno; #45 lo consume sin cambios en #21.

## Preguntas de producto
- D17: ¿se puede cerrar una semana que aun no ha terminado? (recomendado: no, 409 `WEEK_NOT_ENDED`).
- D18: si cambian los defaults, ¿una semana cerrada debe conservar su horario historico? (recomendado: no congelar).
- Supuestos por defecto (revertibles): `daysOff = 7 − daysWorked` (no descuenta dias de tienda cerrada); cerrar una semana
  sin asignaciones esta permitido (D19); respuesta del cierre como objeto con `movements` (D11).

## Recibo de revisión
<pendiente>

## Registro
- 2026-12-07 — creado y planificado (3 fases: #19 → #21 → #22) sobre base `be23e35`. `plan_approved: no`.
- 2026-12-07 — fase 1 (#19) implementada en rama `feature/GH-19-week-overview`: `./mvnw clean verify` verde (645 tests, 0 fallos); pendiente PR con `Closes #19`.
- 2026-12-07 — fase 2 (#21) implementada en rama `feature/GH-21-week-closure` (V9, `Clock` bean, cierre + evento, vista con cierre real): `./mvnw clean verify` verde (457 unit + 245 IT, 0 fallos); pendiente revisión (riesgo high) y PR con `Closes #21`.
- 2026-12-07 — fase 2 (#21) corrección acotada tras revisión opus/high: movimientos aplicados en orden (employeeId, assignment id), violación de `uq_balance_movements_week_closure` → `WEEK_CLOSURE_MOVEMENT_ALREADY_EXISTS` en balance y `WEEK_ALREADY_CLOSED` 409 en el cierre, `closed_at` sin `default now()`. Rebasada sobre develop `4e0edf4` (#16) sin conflictos; V9 sigue libre. `./mvnw clean verify` verde (467 unit + 248 IT).
- 2026-12-07 — fase 2 (#21) mergeada (PR #63). Fase 3 (#22) implementada en rama `feature/GH-22-lock-closed-weeks`: `WeekLockGuard` + `WeekClosedException` en shared, adaptador en `week` (lock compartido), guard en las 8 operaciones, spec con 409 `WEEK_CLOSED`; `./mvnw clean verify` verde (475 unit + 266 IT, 0 fallos); pendiente revisión y PR con `Closes #22`. El filtro de #17 queda como gancho (`closedWeeks`).
- 2026-12-07 — fase 3 (#22): corrección acotada tras revisión opus (corrections: 1 para esta fase): el IT de concurrencia espera a un waiter en `pg_locks` antes de confirmar la edición; descripciones de spec y nota de `closedWeeks` en AGENTS.md. `./mvnw clean verify` verde.

## Decisiones del usuario (2026-12-07)
- D18: no se congela el horario al cerrar; la vista de una semana cerrada muestra el horario efectivo actual.
- Supuestos aceptados: `daysOff = 7 − daysWorked`; se puede cerrar una semana sin asignaciones (201, sin movimientos); el cierre responde con un objeto con `movements`.
- D17: solo se pueden cerrar semanas terminadas; si el domingo de la semana (en `app.timezone`) no ha pasado → 409 `WEEK_NOT_ENDED`. Requiere un bean `Clock` para testear.

## Recibo de revisión — fase 1 (#19)
- Candidato `40ec199160a47b89` (base `8c8d1de`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes; sin corrección.
- Verificado: totales (minutos sumados una vez, escala 2), consultas fijas (IT de sentencias 3 vs 10 asignaciones), dependencias de `week` sin ciclos, REPEATABLE_READ con casos de uso anidados, 400 antes que 404, contrato listo para #21.
- Notas para fases siguientes: #21 sustituye `closed/closedAt/closedBy` constantes en `WeekRestMapper`; #45 necesitará el email del empleado (vía `ListEmployeesByIdUseCase` o ampliando `WeekPlanEntry`).
- Tests: 645 (unit + IT).
- Rebasado sobre develop `bd8a777` (#15): overlap `src/main/resources/static/openapi/v1/shift-planner-api.yaml` (solo adiciones: 234 líneas, 0 borradas); candidato `2f23633bd9ed71a4`; tests 440 unit + 223 IT.

## Recibo de revisión — fase 2 (#21)
- Candidato `a876c8c211ed402c` (base `ba48222`), revisión opus riesgo high: approved-with-notes, sin bloqueantes. Verificado: una sola transacción (rollback ITs reales), lock exclusivo antes de la comprobación y la lectura del plan, signo planned − contracted, diferencia 0 sin movimiento pero en el evento, `WEEK_NOT_ENDED` (lunes 00:00 cerrable), evento solo tras commit, cascade coherente con D6.
- Corrección única: movimientos aplicados por `employeeId` (evita deadlock entre cierres de tiendas con empleados compartidos); violación del índice parcial → 409 `WEEK_ALREADY_CLOSED`; `closedAt` ya consistente (auditoría truncada a µs, cubierto por IT); `default now()` eliminado de V9.
- Rebasado sobre develop `4e0edf4` (#16) sin conflictos. Candidato final `c8d89d7b388bd011`. Tests: 467 unit + 248 IT.

## Recibo de revisión — fase 3 (#22)
- Candidato `ba954b661afaa6fd` (base `2bae907`), revisión opus riesgo medium-high: approved-with-notes, sin bloqueantes. Cobertura completa de las 8 escrituras; sin ciclos de deadlock (cada transacción toma como mucho un advisory lock y siempre antes de los row locks; el cierre solo bloquea filas de employees, los editores solo advisory + filas de asignaciones); orden de errores 400 → 404 → WEEK_CLOSED → otros 409 → 412.
- Corrección única: `WeekLockConcurrencyIT` espera a ver el waiter en `pg_locks` antes de liberar; descripciones de la spec (`EmployeeAlreadyAssigned`, `deleteWeekSchedule`); nota en AGENTS.md sobre `closedWeeks` para #17. Candidato final `370332d545d2aa42`.
- Tests: 475 unit + 266 IT.

- 2026-12-08 — Cerrado: todas las issues del documento mergeadas en develop.
