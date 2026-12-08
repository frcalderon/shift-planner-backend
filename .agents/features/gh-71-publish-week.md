---
slug: gh-71-publish-week
state: closed  # draft | planned | implementing | checking | ready | closed | needs-decision
size: L
risk: medium            # migracion aditiva, contrato REST aditivo, concurrencia con edicion/cierre, PII en emails
plan_approved: yes
base: 7e4ea33
candidate: b36e67276ca26b50  # hash del candidato congelado (candidate.sh)
tests: pass  # pending | pass | fail
review: approved-with-notes  # pending | approved | approved-with-notes | changes-requested
corrections: 1
---

# GH-71 — Publicar una semana planificada y enviar a cada empleado su horario por adelantado

## Objetivo
Accion explicita `POST /stores/{storeId}/weeks/{year}/{week}/publish` (ADMIN y MANAGER, con `StoreAccessGuard`) que guarda
el estado de publicacion de la semana y una foto por empleado de lo publicado, y envia (tras el commit, asincrono, best
effort, en espanol) un email con su horario a cada empleado afectado. Republicar solo avisa a los afectados (cambio de
turnos o de horas contratadas, alta nueva, baja o sin turnos). La vista semanal muestra el estado de publicacion y marca
los cambios desde la ultima publicacion a nivel de semana y de asignacion. El email de cierre (#45) no cambia.

## Contexto
- Worktree `/Users/frank/Development/spb-worktrees/gh-71`, rama `feature/GH-71-publish-week` desde `origin/develop` `7e4ea33`.
  Migraciones hasta V11: esta feature usa **V12**.
- Reutilizable:
  - `week`: `WeekClosureRepository.lockExclusive`/`find`, `WeekLocks` (clave unica del advisory lock por tienda/semana),
    `WeekOverview.of(...)` (dominio puro), `GetWeekOverviewUseCase` (`readOnly` + `REPEATABLE_READ`), `WeekController`
    (`@AdminOrManager` en clase; el cierre es `@AdminOnly`), `WeekRestMapper`, `WeekExceptionHandler`.
  - `CloseWeekUseCase` ya calcula "la semana ha terminado" (`LocalDate.now(clock).isAfter(monday + 6)`) con el bean `Clock`.
  - `planning`: `GetWeekPlanUseCase.get(storeId, IsoWeek)` (3 consultas, llama a `StoreAccessGuard`), `WeekPlanEntry`
    (asignacion, nombre, turnos ordenados, `AssignmentHours`).
  - `notification`: `WeeklyScheduleEmailBuilder` (texto/HTML espanol, tabla de 7 dias, escape HTML), `EmailSender`,
    `mailRetryTemplate` (3 intentos, 1 s y 4 s), patron `@Async @TransactionalEventListener(AFTER_COMMIT)` de
    `WeekClosedNotificationListener`, `WeekClosureEmailIT` (GreenMail + awaitility), `FixedClockConfig`, `WeekFixtures`.
  - `shared/domain/security/CurrentUserProvider` (usuario actual), `shared/domain/exception/WeekClosedException` (409
    `WEEK_CLOSED`), `BusinessRuleViolationException`.
- En el hilo `@Async` no hay usuario: `GetStoreUseCase`/`GetWeekPlanUseCase` no restringen (como en #45).
- `ArchitectureTest.storeScopedUseCasesCheckStoreAccess`: todo `*UseCase` de `week` depende de `StoreAccessGuard`,
  `GetStoreUseCase` o `GetAssignmentUseCase`.

## Criterios de aceptacion
- [ ] `POST .../publish` → 201 `{storeId, year, week, publishedAt, publishedBy, notifiedEmployeeIds}`; persiste la publicacion
      y la foto por empleado en una transaccion.
- [ ] Primera publicacion: se avisa a todos los empleados asignados. Republicar: solo a altas nuevas, a quienes cambiaron
      turnos u horas contratadas y a los que salieron de la semana o se quedaron sin turnos. Sin cambios → 201 con lista vacia
      y ningun email.
- [ ] Semana cerrada → 409 `WEEK_CLOSED`; semana terminada (el domingo ya paso en `app.timezone`) → 409 `WEEK_ALREADY_ENDED`;
      semana sin asignaciones → 409 `WEEK_WITHOUT_ASSIGNMENTS` (ver D14); tienda inexistente → 404; semana ISO invalida → 400.
- [ ] MANAGER solo en sus tiendas (403 en otras); token sin rol conocido → 403; sin token → 401.
- [ ] La vista semanal expone `published`, `publishedAt`, `publishedBy`, `changedSincePublication` (semana),
      `changedSincePublication` por asignacion y `removedEmployees`; numero de consultas constante.
- [ ] Un email por empleado avisado: horario (turnos por dia, dias libres, contratadas/planificadas, sin saldo) o aviso de
      "sin turnos esta semana". Un fallo de SMTP no afecta a la respuesta ni a lo persistido; logs sin PII.
- [ ] Tests unitarios de la comparacion y del builder; ITs (GreenMail, `ManagerStoreScopingIT`); `ArchitectureTest` y
      `./mvnw verify` verdes.

## Decisiones
| Decision | Elegido | Alternativa | Por que |
|---|---|---|---|
| D1 Contexto | Publicacion en **`week`** (hoja: ya depende de `store`, `schedule`, `planning`); email en **`notification`** escuchando `week/domain/event/WeekPublishedEvent`. Grafo: `notification → week` (solo eventos), nadie depende de ninguno | Contexto `publication` nuevo | `week` ya tiene el lock de semana, la clausura (para `WEEK_CLOSED`) y la vista que debe mostrar los flags; un contexto aparte duplicaria eso y tendria que depender de `week`. Sin ciclos |
| D2 Persistencia de la foto | **Una fila por empleado con el contenido normalizado**: `week_publications (id uuid pk, store_id fk stores on delete cascade, iso_year, week_number check 1–53, published_at timestamptz, published_by varchar(100), unique uq_week_publications_store_week)` + `week_publication_employees (publication_id fk on delete cascade, employee_id fk employees on delete cascade, contracted_hours numeric(5,2), shifts text not null, primary key (publication_id, employee_id))`. `shifts` es una forma canonica ordenada (`"1 09:00-13:00,1 17:00-21:00,3 09:45-14:00"`, `""` sin turnos) que (de)serializa solo el mapper JPA | `jsonb`; huella hash; tabla hija de turnos | Comparable exacto y legible en `psql`, permite mostrar despues "que cambio" (un hash no). `jsonb` exigiria el `FormatMapper` JSON de Hibernate 7 con Jackson 3, sin precedentes en el proyecto. Una tabla de turnos anade una entidad mas sin ganancia: la foto nunca se consulta por turno |
| D3 Historial | **Solo la ultima publicacion** por tienda/semana: republicar actualiza `published_at/by` y reemplaza la foto. Entidad `WeekPublicationJpaEntity` con `@ElementCollection @CollectionTable("week_publication_employees")` de un `@Embeddable` (reemplazar la coleccion borra e inserta) | Fila nueva por publicacion (historial) | Ningun requisito pide historial; la comparacion solo necesita la ultima. Unique + lock (D7) garantizan una fila |
| D4 `publishedAt`/`publishedBy` | Los fija el caso de uso: `Instant.now(clock)` y `CurrentUserProvider.current().username()` (`"system"` sin usuario, como `AuditorAware`) | Spring Data Auditing (`@LastModifiedDate/By`) | La fila se sobrescribe y la coleccion se reemplaza: con auditoria el "modificado" depende de que Hibernate detecte cambios en la cabecera. El `Clock` hace los tests deterministas (mismo reloj que `WEEK_ALREADY_ENDED`) |
| D5 Comparacion (dominio puro) | `week/domain/PublishedEmployee(employeeId, contractedHours, List<PublishedShift(day, start, end)>)` (turnos ordenados; ids y auditoria de turnos ignorados) y `week/domain/PublicationDiff.of(Optional<WeekPublication>, List<WeekPlanEntry>)` → por empleado `NEW`, `UPDATED`, `UNCHANGED`, `REMOVED` (en la foto y ya sin asignacion). Igualdad = `contractedHours.compareTo == 0` y misma lista de turnos. Sin publicacion previa todos son `NEW`. Una sola implementacion la usan `PublishWeekUseCase` y `WeekOverview` | Comparar en SQL; flag `dirty` actualizado por cada edicion | La issue exige la misma logica en publicar y en la vista; un flag `dirty` obligaria a tocar todas las mutaciones de `planning` y `schedule` y no detecta "deshacer". Borrar y recrear un turno identico no cuenta como cambio |
| D6 A quien se avisa y con que email | Avisados = `NEW` + `UPDATED` + `REMOVED`. Tipo por estado actual: con ≥1 turno → `SCHEDULE` (horario); asignado sin turnos o `REMOVED` → `NO_SHIFTS` ("no tienes turnos asignados esta semana" si el destinatario es `NEW`, "ya no tienes turnos" si `UPDATED`/`REMOVED`; el texto depende del estado de cada destinatario, no de la publicacion). Una asignacion borrada cuenta como `REMOVED` (decision 3) | Avisar siempre a todos | Decisiones 1 y 3 del producto. Un empleado sin turnos en la primera publicacion recibe `NO_SHIFTS` (supuesto, ver Preguntas) |
| D7 Concurrencia | `PublishWeekUseCase` toma el **advisory lock exclusivo** (`WeekClosureRepository.lockExclusive`, misma clave de `WeekLocks`) antes de leer el plan | Lock compartido; sin lock | Las ediciones toman el compartido: con el exclusivo la foto es exactamente el ultimo estado confirmado (ninguna edicion a medias entre leer el plan y guardar), dos publicaciones simultaneas se serializan (la segunda ve la foto de la primera y no duplica avisos) y publicar/cerrar se excluyen (tras un cierre, la publicacion ve la clausura → `WEEK_CLOSED`). Coste: las ediciones de esa semana esperan los milisegundos de la publicacion. Mismo orden de bloqueo que el cierre (advisory primero) → sin deadlocks |
| D8 Orden de errores | 400 (semana ISO) → `GetStoreUseCase` (403/404) → lock exclusivo → `WEEK_CLOSED` → `WEEK_ALREADY_ENDED` → plan → `WEEK_WITHOUT_ASSIGNMENTS` (D14) → guardar → evento | Comprobar "terminada" antes del lock | Una semana cerrada siempre ha terminado: si "terminada" fuera antes, `WEEK_CLOSED` (decision 4) nunca saldria. `WEEK_CLOSED` reutiliza `WeekClosedException` (ya traducida por `ApiExceptionHandler`) |
| D9 "Semana terminada" | Extraer el predicado de `CloseWeekUseCase` a `IsoWeek.hasEndedBy(LocalDate today)` (`today.isAfter(monday().plusDays(6))`) y usarlo en ambos casos de uso. Publicar el propio domingo esta permitido | Duplicar la expresion | Misma regla que `WEEK_NOT_ENDED`, en un solo sitio; refactor sin cambio de comportamiento del cierre |
| D10 Republicar sin cambios | 201 con la publicacion actualizada (`publishedAt/By` nuevos) y `notifiedEmployeeIds: []`; no se publica evento | 409 / 200 sin persistir | Por defecto del orquestador: idempotente para el usuario, confirma que el manager reviso la semana |
| D11 Contrato del endpoint | `POST /stores/{storeId}/weeks/{year}/{week}/publish` sin cuerpo → 201 `WeekPublicationResponse {storeId, year, week, publishedAt, publishedBy, notifiedEmployeeIds: [uuid]}` (empleados a los que se intenta avisar; el envio es best effort), sin `Location`. 409 con ejemplos `WEEK_CLOSED`, `WEEK_ALREADY_ENDED`, `WEEK_WITHOUT_ASSIGNMENTS` (extras `storeId`, `year`, `week`), 400/401/403/404/500. Sin `@AdminOnly` (ADMIN y MANAGER) | Lista de objetos `{employeeId, type}` | Por defecto del orquestador; el tipo de email es un detalle de `notification` |
| D12 Evento | `WeekPublishedEvent(publicationId, storeId, IsoWeek week, List<Recipient(employeeId, Kind kind /*SCHEDULE, NO_SHIFTS*/, boolean firstTime /*estado NEW*/, PublishedEmployee published /*null si REMOVED*/, AssignmentHours hours /*null si REMOVED*/)>)`, publicado en la transaccion solo si hay destinatarios. Lleva **lo publicado** (turnos y horas) | Releer el plan tras el commit (como #45) | A diferencia de una semana cerrada, una publicada sigue editable: releer podria enviar un horario distinto de la foto. Las horas salen de `WeekPlanEntry.hours()` (regla: solo `PlannedHours` calcula horas). Nombre/email y tienda se releen tras el commit con `ListEmployeesByIdUseCase`/`GetStoreUseCase` |
| D13 Vista semanal | `WeekOverview.of(..., Optional<WeekPublication>)` usa `PublicationDiff`. Respuesta: `published`, `publishedAt`/`publishedBy` (`null` sin publicar), `changedSincePublication` (semana: algun `NEW`/`UPDATED`/`REMOVED`; `false` si nunca se publico), `removedEmployees: [{employeeId, employeeName}]` (vacio si no hay) y `changedSincePublication` en `WeekAssignmentOverview` (`NEW` o `UPDATED`; `false` sin publicar). Nombres de los `REMOVED` con `ListEmployeesByIdUseCase` solo si hay alguno → consultas constantes (+1 publicacion, +1 opcional) | Solo `removedEmployeeIds` | El frontend necesita nombres para decir quien salio; la consulta es por lote |
| D14 Semana sin asignaciones ya publicada | **Decidido (orquestador, aplica las decisiones 3 y 4)**: `WEEK_WITHOUT_ASSIGNMENTS` solo si la semana **nunca** se publico; si ya se publico y ahora no tiene asignaciones, republicar se permite y avisa a los `REMOVED` | 409 siempre | Con 409 siempre, las decisiones 3 y 4 chocan: quitar a todos tras publicar haria imposible avisar a los que salieron |
| D15 Email | Nuevos metodos en `WeeklyScheduleEmailBuilder` (o builder hermano `PublishedScheduleEmailBuilder` en el mismo paquete si crece) reutilizando fechas, tabla de dias, formato de horas y escape; `buildPublished(storeName, week, published, hours, employee, firstTime)` (asunto `Tu horario de la semana 2026-W49` / `Tu horario actualizado ...`, sin saldo ni diferencia) y `buildNoShifts(storeName, week, employee, firstTime)`. El metodo de cierre y su texto no cambian | Plantillas nuevas desde cero | Mismo formato que #45 sin duplicar helpers; asunto sin datos del usuario |
| D16 Envio | `WeekPublishedNotificationListener` (`@Async @TransactionalEventListener(AFTER_COMMIT)`), por destinatario con `mailRetryTemplate`, aislamiento por empleado, logs con `employeeId`/`publicationId` y tipo de excepcion. Extraer el bucle de envio con reintento a `notification/application/service/EmailDelivery` y usarlo tambien en `WeekClosedNotificationListener` (sin cambiar su comportamiento) | Copiar el bucle | Misma politica best effort que #45 en un solo sitio |

## Plan

### Fase 1 — Publicar la semana (migracion, dominio, caso de uso, endpoint, evento)
- Riesgo: medium (migracion, contrato nuevo, lock exclusivo)
- Ficheros previstos (bajo `src/main/java/com/frcalderon/shiftplanner/`):
  - `src/main/resources/db/migration/V12__create_week_publications.sql` (D2)
  - `shared/domain/IsoWeek.java` (`hasEndedBy`, D9); `week/application/usecase/CloseWeekUseCase.java` lo usa
  - `week/domain/{WeekPublication, PublishedEmployee, PublishedShift, PublicationDiff, WeekPublicationResult}.java`
  - `week/domain/event/WeekPublishedEvent.java` (D12)
  - `week/domain/exception/{WeekAlreadyEndedException, WeekWithoutAssignmentsException}.java` (`BusinessRuleViolationException`, extras `storeId`, `year`, `week`)
  - `week/domain/repository/WeekPublicationRepository.java` (`find(storeId, week)`, `save`)
  - `week/application/usecase/PublishWeekUseCase.java` (`@Transactional`, D7/D8; inyecta `Clock`, `CurrentUserProvider`, `ApplicationEventPublisher`)
  - `week/infrastructure/adapter/out/jpa/{WeekPublicationJpaEntity, PublishedEmployeeEmbeddable, WeekPublicationJpaRepository, WeekPublicationJpaMapper, WeekPublicationJpaAdapter, PublishedShiftsCodec}.java`
  - `WeekController` (`publishWeek`, sin `@AdminOnly`), `WeekRestMapper`; spec: `POST .../publish`, `WeekPublicationResponse`, ejemplos de los tres 409
  - `AGENTS.md`: publicacion en `week` (lock exclusivo, orden de errores, foto, `hasEndedBy`)
- Tests que la demuestran:
  - `IsoWeekTest` (`hasEndedBy`: domingo no, lunes siguiente si, W53)
  - `PublicationDiffTest`: sin publicacion → todos `NEW`; sin cambios → `UNCHANGED`; turno movido/anadido/borrado, horas contratadas (30 vs 30.00 igual) → `UPDATED`; turno borrado y recreado igual → `UNCHANGED`; asignacion borrada → `REMOVED`; quedarse sin turnos → `UPDATED` con tipo `NO_SHIFTS`
  - `PublishWeekUseCaseTest` (Mockito): orden tienda → lock → closed → ended → plan → save → evento; `StoreAccessDeniedException` sin lectura ni escritura; 409 de cada caso sin guardar; sin cambios no publica evento; destinatarios y tipos correctos; `publishedAt` del `Clock`
  - `PublishedShiftsCodecTest` (ida y vuelta, vacio, orden)
  - `WeekControllerTest`: 201, 409 (los tres codigos), 404, 400, 401 sin token, 403 `withoutKnownRoles`, 201 con `TestJwts.manager()`
  - `WeekPublicationApiIT` (`@IntegrationTest`, `FixedClockConfig`, `TestTokens`): primera publicacion avisa a todos; republicar sin cambios → lista vacia; editar un turno de A, horas de B, alta de C, borrar asignacion de D, dejar sin turnos a E → avisados exactamente A, B, C, D, E; cerrada → `WEEK_CLOSED`; terminada → `WEEK_ALREADY_ENDED`; sin asignaciones → `WEEK_WITHOUT_ASSIGNMENTS`; borrar tienda/empleado no falla por la foto (cascade)
  - `WeekPublishedEventIT`: listener de test `AFTER_COMMIT` recibe el evento una vez con los destinatarios; ninguno en 409 ni sin cambios
  - `WeekPublicationConcurrencyIT`: dos publicaciones en paralelo → ambas 201, una avisa y la otra no; una edicion con transaccion abierta (lock compartido) hace esperar a la publicacion, que la incluye en la foto (patron de `WeekLockConcurrencyIT`)
  - `ManagerStoreScopingIT`: publicar propia tienda 201, otra 403
  - `ArchitectureTest` sin cambios de reglas (`PublishWeekUseCase` depende de `GetStoreUseCase`)
- [x] Migracion y persistencia
- [x] Dominio y comparacion
- [x] Caso de uso, evento, endpoint y spec
- [x] Tests y `AGENTS.md`
- [x] `./mvnw verify` verde. Hecho cuando: publicar responde con los avisados correctos y el evento sale solo tras commit

### Fase 2 — Estado de publicacion y cambios en la vista semanal
- Riesgo: low (lectura; contrato aditivo de respuesta)
- Ficheros previstos:
  - `week/domain/WeekOverview.java` (publicacion, `changedSincePublication`, por asignacion, `removedEmployeeIds`)
  - `week/application/usecase/GetWeekOverviewUseCase.java` (lee la publicacion; nombres de removidos con `ListEmployeesByIdUseCase` solo si hay)
  - `WeekRestMapper`; spec: campos nuevos requeridos en `WeekOverviewResponse` y `WeekAssignmentOverview`, schema `RemovedEmployee`, ejemplo y descripcion
  - `AGENTS.md`: flags de la vista
- Tests que la demuestran:
  - `WeekOverviewTest`: sin publicar (todo `false`, `null`); publicada sin cambios; asignacion cambiada/nueva; empleado removido → flag de semana y `removedEmployees`
  - `GetWeekOverviewUseCaseTest`: no consulta empleados si no hay removidos
  - `WeekControllerTest`: serializacion de los campos nuevos
  - `WeekOverviewApiIT`: publicar, editar, comprobar flags y `publishedBy`; tras republicar todo vuelve a `false`; numero de sentencias constante (3 vs 10 asignaciones)
- [x] Dominio y caso de uso
- [x] Spec y mapper
- [x] Tests y `AGENTS.md`
- [x] `./mvnw verify` verde. Hecho cuando: la vista refleja exactamente la misma comparacion que la publicacion

### Fase 3 — Emails de publicacion
- Riesgo: medium (PII, asincronia, refactor del listener de #45)
- Ficheros previstos:
  - `notification/application/service/WeeklyScheduleEmailBuilder.java` (D15) y `EmailDelivery.java` (D16)
  - `notification/application/listener/WeekPublishedNotificationListener.java`; `WeekClosedNotificationListener.java` usa `EmailDelivery`
  - `AGENTS.md`: contexto `notification` (evento de publicacion, tipos de email, best effort)
- Tests que la demuestran:
  - `WeeklyScheduleEmailBuilderTest`: horario publicado (turno partido, libres, contratadas/planificadas, sin saldo ni diferencia), variante actualizada, `NO_SHIFTS` (primera vez y tras publicar), escape HTML, asunto sin datos personales; los tests del email de cierre siguen igual
  - `WeekPublishedNotificationListenerTest`: un email por destinatario segun tipo, reintento y aislamiento por empleado, nunca propaga, log sin email ni nombre
  - `WeekClosedNotificationListenerTest` sigue verde
  - `WeekPublicationEmailIT` (GreenMail + awaitility): primera publicacion de 3 empleados → 3 emails con contenido; republicacion tras editar uno y borrar otro → 2 emails (horario actualizado y "ya no tienes turnos"); sin cambios → ninguno; SMTP parado → 201 y publicacion persistida
  - `WeekClosureEmailIT` sigue verde (email de cierre intacto)
- [x] Builder y `EmailDelivery`
- [x] Listener
- [x] Tests y `AGENTS.md`
- [x] `./mvnw verify` verde. Hecho cuando: criterios de email verificados; PR con `Closes #71`

Las fases 2 y 3 son independientes entre si; ambas dependen de la 1. Una sola PR al final (o una por fase, a elegir).

## Riesgos transversales
- **Migracion V12** (low): dos tablas nuevas vacias, sin tocar datos. `employee_id` con `on delete cascade` para no bloquear el
  borrado de empleados ya sin asignaciones (los adaptadores de `employee` solo traducen las FK de `weekly_assignments`).
- **Contrato de API** (low-medium): endpoint nuevo y campos nuevos requeridos en la respuesta de la vista (aditivo para
  clientes; v1). La spec manda; `ApiDocumentationIT` valida.
- **Concurrencia** (medium): D7. El lock exclusivo debe tomarse antes de leer el plan y la clausura; publicar hace esperar a las
  ediciones de esa semana durante la transaccion (corta). Orden de locks igual que el cierre.
- **Seguridad/PII** (medium): MANAGER restringido via `GetStoreUseCase` (y `GetWeekPlanUseCase`); el endpoint no es
  `@AdminOnly`. Logs solo con ids; HTML escapado; asunto sin datos personales.
- **Fiabilidad** (low): best effort como #45 (sin outbox): un email perdido no se reenvia salvo republicando tras otro cambio;
  la foto se guarda aunque el email falle, asi que republicar sin cambios no reenvia. Aceptado por producto.
- **Rendimiento** (low): publicar = 3 consultas del plan + 1 lectura y 1 reemplazo de la foto; la vista suma 1–2 consultas fijas.
- **Compatibilidad**: el email de cierre y `WeekClosedEvent` no cambian; `CloseWeekUseCase` solo cambia el predicado a `hasEndedBy`.

## Preguntas de producto
- **D14 (decidido por el orquestador)**: una semana ya publicada que se queda sin asignaciones se puede republicar para avisar
  a quienes salieron (409 `WEEK_WITHOUT_ASSIGNMENTS` solo si nunca se publico). Es la unica forma de cumplir a la vez las decisiones 3 y 4.
- Supuestos por defecto (revertibles): un empleado asignado sin turnos recibe el email "no tienes turnos esta semana" (tambien
  en la primera publicacion); un cambio solo de horas contratadas de un empleado sin turnos le reenvia ese aviso; republicar
  sin cambios responde 201 con lista vacia; la vista lista los removidos con su nombre.

## Recibo de revisión
```
base: 7e4ea33   candidate: b36e67276ca26b50   riesgo: medium
tests: pass (./mvnw -q verify: 598 unit + 343 IT)
veredicto: approved-with-notes (revisión opus sobre ca407d7cc308ee22; re-revisión acotada sonnet sobre b36e67276ca26b50)
correcciones: 1 (fb5bc30: redacción del email por destinatario con `firstTime`; ConcurrencyIT con solape forzado; WeekPublicationJpaAdapterIT)
notas: ConcurrencyIT no libera el lock en finally si falla la espera (acotado a 30 s); cuenta todos los advisory locks no concedidos de la BD (válido sin ITs en paralelo); el adapter IT no cuenta filas de turnos (cubierto por la comparación del dominio).
```

## Registro
- 2026-12-08 — creado y planificado (3 fases) sobre `develop` `7e4ea33`. `plan_approved: no`.
- 2026-12-08 — fase 1 hecha (publicar semana: V12, dominio, caso de uso, endpoint, evento, tests; `./mvnw verify` verde: 581 unitarios + 333 IT) en `57b5ca6`.
- 2026-12-08 — fase 2 hecha (vista semanal con estado de publicación, cambios y removidos; `./mvnw verify` verde: 587 unitarios + 335 IT) en `49fc8e5`.
- 2026-12-08 — fase 3 hecha (emails de publicación: builder, `EmailDelivery`, listener, tests; `./mvnw verify` verde: 597 unitarios + 340 IT) en `ec30119`.
- 2026-12-08 — ronda de correccion de la revision: texto del email por estado de cada destinatario (`firstTime` en `Recipient`, sin `republication` en el evento; D6/D12/D15), `WeekPublicationConcurrencyIT` demuestra el solape con `pg_locks`, nuevo `WeekPublicationJpaAdapterIT`.
- 2026-12-08 — mergeado en `develop` en la PR #72 (merge `7c94b5d`); documento cerrado.
