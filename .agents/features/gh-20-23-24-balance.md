---
slug: gh-20-23-24-balance
state: closed  # draft | planned | implementing | checking | ready | closed | needs-decision
size: L
risk: medium
plan_approved: yes
base: 5bc59ac2783215d721bb89545e5f341155523c30
candidate: e685191bda7e00b7 # hash del candidato congelado (candidate.sh)
tests: pass  # pending | pass | fail
review: approved-with-notes  # pending | approved | approved-with-notes | changes-requested
corrections: 1
---

# Saldo de horas del empleado (GH-20, GH-23, GH-24)

## Objetivo
Llevar el saldo de horas de cada empleado como libro de movimientos inmutables (`BalanceMovement`) mas un
`currentBalance` desnormalizado en el empleado. Convencion: positivo = la empresa debe horas al empleado.
GH-20 pone el modelo y el servicio `applyMovement`; GH-23 expone ajustes manuales; GH-24 lista los movimientos.
Tres PRs contra `develop`, en orden 20 -> 23 -> 24, ramas `feature/GH-<n>-<slug>`.

## Contexto
- Base `06ee239`: contextos `store` y `employee` (referencia). `Employee` es un record
  `(id, name, email, defaultContractedHours, audit)`; `EmployeeJpaEntity` con `@Version`; `EmployeeMapper`
  (`toUpdated`/`toDeleted`, `unmappedTargetPolicy = ERROR`); `EmployeeJpaAdapter` traduce la unique de email.
- `DeleteEmployeeUseCase` tiene `TODO(#13, #20)`: 409 si hay movimientos de saldo.
- Migraciones: V1-V4 usadas; V5 (#11) y V6+ (#13, #14) en vuelo. Renumerada a **V6** (V5 ya en develop) (una sola migracion, en la
  fase 20). Renumerar al rebasar sobre `develop` si cambian.
- Spec: `src/main/resources/static/openapi/v1/shift-planner-api.yaml` (API First; tag nuevo `Balance`).
- Peligro detectado: si `currentBalance` entra en el record `Employee` y la entidad lo persiste en el PUT,
  un `merge` con un valor leido antes pisaria movimientos concurrentes (lost update). Ver decisiones D1/D2.

## Criterios de aceptacion
- [ ] Tras N movimientos, `currentBalance` = suma exacta de `hoursAmount` (tambien con aplicaciones concurrentes).
- [ ] `EmployeeResponse` incluye `currentBalance` (`0.00` para empleados nuevos); no es escribible por POST/PUT.
- [ ] Un PUT de empleado nunca modifica `currentBalance`, y aplicar un movimiento no invalida el `If-Match` del cliente.
- [ ] Borrar un empleado con movimientos -> 409 `EMPLOYEE_HAS_BALANCE_MOVEMENTS`.
- [ ] `POST /employees/{employeeId}/balance/adjustments` -> 201 con movimiento + `currentBalance`; 400 (hours = 0, escala > 2,
      reason en blanco, fuera de rango); 404 empleado inexistente.
- [ ] `GET /employees/{employeeId}/balance/movements` paginado, mas nuevo primero (`createdAt desc, id desc`), filtros
      `type`, `from`, `to`; 404 si el empleado no existe; 400 si `from > to` o `type` invalido.
- [ ] ArchUnit en verde (sin ciclos), `./mvnw verify` en verde.

## Decisiones
| Decisión | Elegido | Alternativa | Por qué |
|---|---|---|---|
| D1 Donde vive `currentBalance` | Columna `current_balance numeric(9,2) not null default 0` en `employees`; la posee el contexto `employee` (campo de solo lectura en `Employee`) | Tabla/proyeccion propia en `balance` + join en la respuesta | La respuesta de empleado lo necesita sin dependencia `employee -> balance`; una columna evita joins y ciclos |
| D2 Concurrencia | Incremento atomico `update employees set current_balance = current_balance + :x where id = :id` (lock de fila), sin tocar `version`; la entidad marca `currentBalance` como `@Column(updatable = false)` para que el PUT/merge jamas lo escriba | `@Version` de empleado con reintentos | Con `@Version` cada movimiento invalidaria el `If-Match` del cliente (412 espurios) y exigiria reintentos; el incremento atomico es correcto sin ellos. Efecto colateral aceptado: `updatedAt` del empleado no cambia por un movimiento |
| D3 Contexto y direccion de dependencia | Nuevo contexto `balance` que depende de `employee` (`balance -> employee`, nunca al reves). `employee` expone en su puerto `EmployeeRepository` `BigDecimal addToBalance(UUID id, BigDecimal delta)` (vacio/excepcion si no existe) | `employee` llama a `balance` | Mantiene el grafo sin ciclos; `balance` reutiliza `findById`/`EmployeeNotFoundException` |
| D4 `applyMovement` | `ApplyBalanceMovementUseCase.apply(BalanceMovement)` `@Transactional`: valida existencia, inserta movimiento y llama a `addToBalance` en la misma transaccion; devuelve movimiento + nuevo saldo. Usado por GH-23 y, mas adelante, por el cierre semanal | Servicio de dominio | Convencion de casos de uso concretos; GH-23 y el cierre semanal lo llaman |
| D5 Inmutabilidad | Sin `update`/`delete` en el puerto `BalanceMovementRepository`, sin setters en la entidad, `@Immutable` de Hibernate; sin `@Version` ni `updatedAt` | Trigger de BD que bloquee UPDATE/DELETE | Suficiente a nivel de aplicacion; el trigger se puede anadir luego |
| D6 Borrado de empleado con movimientos | FK `balance_movements.employee_id` `on delete no action` (constraint `fk_balance_movements_employee`; con RESTRICT Postgres da SQLState 23001 y Hibernate no extrae el nombre de la constraint); `EmployeeJpaAdapter.delete` traduce esa constraint a `EmployeeHasBalanceMovementsException` (`BusinessRuleViolationException`, code `EMPLOYEE_HAS_BALANCE_MOVEMENTS`, propiedad `employeeId`); se quita la parte #20 del TODO (queda #13) | Pre-comprobacion con `exists` en el caso de uso | Una pre-comprobacion requeriria `employee -> balance` (ciclo) y tendria carrera; el nombre de la constraint es solo un string, sin dependencia de codigo |
| D7 Tienda en movimientos | `store_id` nullable FK a `stores` `on delete no action` (mismo motivo que D6); igual que D6, traducir en el adapter de `store` a 409 `STORE_HAS_BALANCE_MOVEMENTS` si ya existe un caso de borrado de tienda | Sin FK | Integridad referencial; el borrado de tienda no debe acabar en 500 |
| D8 Invariantes de `BalanceMovement` (dominio, `InvalidBalanceMovementException`) | `hoursAmount` no nulo, ≠ 0, escala ≤ 2 (se normaliza a 2), `abs <= 9999.99`; `reason` no en blanco, sin `\0`, <= 500; `WEEK_CLOSURE` exige `year`, `weekNumber` (1-53) y `storeId`; `MANUAL_ADJUSTMENT` los exige nulos | Validar en el controller | Convencion del proyecto: reglas en el constructor del record. Un cierre de semana puede dar 0 horas? No: si la semana cuadra se omite el movimiento (nota para el cierre semanal) |
| D9 `createdBy` | `@CreatedBy` con el `AuditorAware` existente (`"system"`), columna `not null` como el resto | Nullable hasta auth | Coherente con la convencion de auditoria; cuando haya auth se rellena solo |
| D10 Orden y paginacion GH-24 | `Specification` con filtros + orden `createdAt desc, id desc` (UUID v7 es ordenable en el tiempo, sirve de desempate); indice `(employee_id, created_at desc, id desc)`; `PageResult` | Keyset | Convencion del proyecto |
| D11 Semantica de `from`/`to` | Fechas `yyyy-MM-dd` interpretadas en la zona `Europe/Madrid` (bean `ZoneId`/`Clock` en `shared/infrastructure/config`, propiedad `shiftplanner.timezone`, default `Europe/Madrid`); ambos inclusivos: `createdAt >= from 00:00` y `createdAt < (to + 1 dia) 00:00` | Dias UTC | Producto opera en Espana; DST resuelto con `ZonedDateTime`. Cambiar la zona es un solo valor. No es pregunta de producto salvo que el cliente no este en Espana |
| D12 Respuesta de ajuste | `201` sin `Location` (convencion), cuerpo `BalanceAdjustmentResponse {movement, currentBalance}` | 200 | Se crea un recurso |
| D13 Rutas | Un `BalanceController` (contexto `balance`) para `/employees/{employeeId}/balance/...`, con su `BalanceExceptionHandler` (`CONTEXT_ORDER`) | Meter rutas en `EmployeeController` | Evita `employee -> balance` |

## Plan
### Fase 1 — GH-20: modelo de saldo, `currentBalance` y `applyMovement`
- Riesgo: medium (migracion, cambio de contrato de `Employee`, concurrencia)
- Rama: `feature/GH-20-balance-movements`
- Ficheros previstos:
  - `db/migration/V6__create_balance_movements.sql`: tabla `balance_movements`
    (`id uuid pk, employee_id fk restrict, hours_amount numeric(7,2) not null check (<> 0), type varchar(30) check in (...),
    reason varchar(500) not null, year int, week_number int, store_id fk restrict, created_at/created_by not null`; check de
    coherencia tipo/semana/tienda; indice D10) y `alter table employees add column current_balance numeric(9,2) not null default 0`.
  - `employee`: `Employee` (+`currentBalance`, no validable por el usuario, `null` -> 0.00 en creacion),
    `EmployeeMapper` (`toUpdated`/`toDeleted` conservan el saldo cargado), `CreateEmployeeUseCase`,
    `EmployeeRepository.addToBalance`, `EmployeeJpaEntity` (campo `updatable = false`), `EmployeeJpaRepository`
    (`@Modifying @Query` + lectura posterior en la misma transaccion), `EmployeeJpaAdapter` (+traduccion D6),
    `EmployeeHasBalanceMovementsException`, `EmployeeExceptionHandler` si hace falta, `DeleteEmployeeUseCase` (TODO), `EmployeeRestMapper`.
  - `balance/domain`: `BalanceMovement`, `BalanceMovementType`, `exception/InvalidBalanceMovementException`,
    `repository/BalanceMovementRepository` (`save`).
  - `balance/application/usecase/ApplyBalanceMovementUseCase`.
  - `balance/infrastructure/adapter/out/jpa`: entidad inmutable, repo Spring Data, `BalanceMovementJpaMapper`, adapter.
  - Spec: `currentBalance` (`number`, `readOnly`, 2 decimales) en `EmployeeResponse`.
  - Si existe borrado de tienda: traduccion D7 en el adapter de `store`.
- Tests que la demuestran:
  - `BalanceMovementTest` (invariantes D8), `ApplyBalanceMovementUseCaseTest` (mock: orden, empleado inexistente).
  - `EmployeeJpaAdapterIT`/`ApplyBalanceMovementIT` (Testcontainers): N movimientos mixtos -> saldo = suma; N hilos
    concurrentes (p. ej. 50 x +0.25) -> suma exacta; PUT con version correcta tras movimientos no da 412 y no altera el saldo;
    PUT con saldo "viejo" no lo pisa; delete con movimientos -> 409 `EMPLOYEE_HAS_BALANCE_MOVEMENTS`.
  - `EmployeeControllerTest`/`EmployeeApiIT`: `currentBalance` en la respuesta; `ArchitectureTest`.
- [x] Migracion y entidades; [x] dominio y caso de uso; [x] `addToBalance` atomico; [x] 409 en borrado; [x] spec + mapper REST
- [x] `./mvnw verify` en verde
- Criterio de hecho: criterios 1-4 y 7 cumplidos; PR a `develop` con `Closes #20`.

### Fase 2 — GH-23: ajuste manual
- Riesgo: low
- Rama: `feature/GH-23-balance-adjustments` (sobre develop tras mergear GH-20)
- Ficheros previstos:
  - Spec: `POST /employees/{employeeId}/balance/adjustments`, `CreateBalanceAdjustmentRequest {hours, reason}`
    (`hours` obligatorio, `reason` obligatorio con `maxLength 500`), `BalanceMovementResponse`, `BalanceAdjustmentResponse`.
  - `balance/application/usecase/CreateBalanceAdjustmentUseCase` (construye `MANUAL_ADJUSTMENT` y delega en D4),
    `balance/infrastructure/adapter/in/rest/{BalanceController, BalanceRestMapper, BalanceExceptionHandler}`.
- Tests que la demuestran: `CreateBalanceAdjustmentUseCaseTest`; `BalanceControllerTest` (`@WebMvcTest`: 201, 400 con
  `errors[{field, code, message}]`, 404); `BalanceApiIT`: ajuste positivo y negativo, saldo reflejado en `GET /employees/{id}`.
- [x] spec + controller + handler; [x] tests; [x] `./mvnw verify`
- Criterio de hecho: criterio 5 cumplido; PR con `Closes #23`.

### Fase 3 — GH-24: listado de movimientos
- Riesgo: low
- Rama: `feature/GH-24-balance-movements-list`
- Ficheros previstos:
  - Spec: `GET /employees/{employeeId}/balance/movements` (`page`, `size`, `type`, `from`, `to`) y `BalanceMovementPage`.
  - `ListBalanceMovementsUseCase.list(employeeId, type, from, to, page, size)` (404 si no existe; `from > to` -> 400
    via excepcion de dominio de validacion); conversion fecha -> instante con el `ZoneId` de D11 en el caso de uso (el
    puerto recibe `Instant` desde/hasta-exclusivo).
  - `BalanceMovementRepository.findAll(...)` + `BalanceMovementSpecifications` (filtros + orden), mapper REST, controller.
  - Bean `ZoneId`/propiedad de zona en `shared/infrastructure/config` si no existe.
- Tests que la demuestran: `ListBalanceMovementsUseCaseTest`; `BalanceMovementJpaAdapterIT` (orden con empates en
  `created_at`, filtros, limites inclusivos de `from`/`to` y paginacion, caso de cambio de hora DST); `BalanceControllerTest` (400
  tipo invalido/`from > to`, 404); `BalanceApiIT` de extremo a extremo.
- [x] spec + use case + specs JPA; [x] tests; [x] `./mvnw verify`
- Criterio de hecho: criterio 6 cumplido; PR con `Closes #24`.

## Riesgos transversales
- Migracion: `add column ... not null default 0` en `employees` es segura (tabla pequena; en PG 18 sin reescritura). Numeracion V6
  provisional: renumerar al rebasar cuando entren V5/V6+ (comprobar tambien constraint names y orden de FK a `stores`).
- Contrato: campo nuevo de respuesta (compatible hacia atras). Cuidar que `Employee` con `currentBalance` no rompa los tests de
  `Employee` y mappers existentes (la politica `ERROR` de MapStruct lo detectara).
- Concurrencia: correcta por incremento atomico; el lector de `currentBalance` puede ver un valor ligeramente anterior a un movimiento
  en curso (READ COMMITTED), aceptable. Los hilos virtuales no afectan (sin `synchronized`).
- Acoplamiento por nombre de constraint entre `employee`/`store` y `balance`: cubrirlo con IT para que un rename falle en test.
- Fase 2 (#23): traducir la carrera de FK (empleado borrado entre `findById` y `save`) a `EmployeeNotFoundException`.
- Cierre semanal (#21): validar year/semana ISO de los `WEEK_CLOSURE` con `IsoWeek` e idempotencia.
- Seguridad en espera: `createdBy = "system"`; los ajustes manuales necesitaran rol cuando exista el modelo (#27/#28).
- Cierre semanal (futuro) debera llamar a `ApplyBalanceMovementUseCase`, incluida idempotencia por (empleado, year, week, store):
  no se impone ahora (no hay requisito); anotarlo como posible unique parcial en esa issue.

## Preguntas de producto
Ninguna bloqueante. Supuestos a confirmar cuando convenga: zona horaria `Europe/Madrid` (D11) y tope de 9999.99 h por movimiento (D8).

## Recibo de revisión
<pendiente>

## Registro
- 2026-12-07 — creado y planificado (plan_approved: no).
- 2026-12-07 — fase 1 (GH-20) implementada: `./mvnw test` 227 OK, `./mvnw verify` 96 IT OK. FK `no action` en lugar de `restrict` (Hibernate no extrae el nombre de la constraint con RESTRICT); migracion V6.

## Aprobación (orquestador, 2026-12-07)
- Plan aprobado por delegación del usuario (decisiones dentro de convenciones). Supuestos por defecto comunicados al usuario: zona `Europe/Madrid` (propiedad configurable) y tope de 9999.99 h por movimiento.
- Migraciones: al rebasar, renumerar a la siguiente versión libre de develop.
- 2026-12-07 — correccion 1 de revision: IT de rollback de `apply`, `save` rechaza id no nulo, doc actualizado (D6/D7, base, notas fases 2 y #21).
- 2026-12-07 — rebase sobre develop 1bff8b6 (ff-only, sin conflictos); migracion renumerada V8 -> V6.

## Recibo de revisión — fase 1 (#20)
- Candidato `1a75dc9717e52ff3` (base `a5aa508`), revisión opus riesgo medium-high: approved-with-notes, sin bloqueantes (concurrencia y lost updates verificados).
- Corrección única: IT de rollback tras el insert, adapter rechaza movimientos con id, decisiones D6/D7 actualizadas (`no action`). Verificada por el orquestador (candidato `a8597ec5fae91e4b`).
- Rebasado sobre develop `1bff8b6` sin conflictos; migración renumerada V8 → V6.
- Tests: 267 unit + 111 IT.
- 2026-12-07 — fase 2 (GH-23) implementada: `POST /employees/{employeeId}/balance/adjustments` (spec, `CreateBalanceAdjustmentUseCase`, `BalanceController`/`BalanceRestMapper`/`BalanceExceptionHandler`), carrera de FK de empleado traducida a `EmployeeNotFoundException` en `BalanceMovementJpaAdapter`; `./mvnw clean verify` 275 unit + 115 IT OK.
- 2026-12-07 — correccion de revision #23: el handler de balance traduce el campo `hoursAmount` del dominio a `hours` en `errors[].field` (dominio intacto); spec 400 aclara que `errors[].field` son campos de la peticion.

## Recibo de revisión — fase 2 (#23)
- Candidato `7e00ab27faa38880` (base `0d6b211`), revisión sonnet riesgo low: approved-with-notes, sin bloqueantes.
- Corrección única: los errores de dominio del ajuste se reportan en el campo de la petición `hours` (no `hoursAmount`); el texto de `message` no se traduce (el frontend usa `field`/`code`). Verificada por el orquestador. Candidato final `7841f7fff3b61bc4`.
- Tests: 275 unit + 115 IT.
- Rebasado sobre develop `72e71dd`: conflicto solo en la spec, resuelto solo con adiciones; candidato `db284305c81bfd6e`; 284 unit + 126 IT.
- 2026-12-07 — fase 3 (GH-24) implementada: `GET /employees/{employeeId}/balance/movements` (spec, `ListBalanceMovementsUseCase`, `BalanceMovementSpecifications`, bean `ZoneId` con propiedad `app.timezone`, default Europe/Madrid); `./mvnw clean verify` 296 unit + 135 IT OK.

## Recibo de revisión — fase 3 (#24)
- Candidato `2b26ab8e1a9d6ba3` (base `6e5b1e5`), revisión sonnet riesgo low: approved-with-notes, sin bloqueantes.
- Ajuste del orquestador: el mensaje de `type` inválido se construye desde `BalanceMovementType.values()` (BalanceControllerTest en verde). Candidato final `1b6bb318f9b3d8b4`.
- Notas aceptadas: `from > to` (400) antes que 404; filtro `type` tras el escaneo del índice; enum por `$ref` opcional.
- Tests: 296 unit + 135 IT.
- Rebasado sobre develop `5bc59ac` (#13, #50): conflictos en `BalanceMovementJpaAdapter` (se usa el helper compartido `ConstraintViolations.isViolationOf` y se conservan `findByEmployee`) y en el yaml de OpenAPI (se conservan ambos bloques, rutas de assignments y de movements). Candidato `e685191bda7e00b7`. Tests: 341 unit + 155 IT.

- 2026-12-08 — Cerrado: todas las issues del documento mergeadas en develop.
