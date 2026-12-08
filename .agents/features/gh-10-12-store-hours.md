---
slug: gh-10-12-store-hours
state: closed  # draft | planned | implementing | checking | ready | closed | needs-decision
size: L                 # S | M | L
risk: medium            # low | medium | high
plan_approved: yes       # yes cuando el usuario aprueba el plan
base: 0d6b21138b041a7ba75ecad7b20293a58078dcf7
candidate: cb7c5a205adab9a9 # hash del candidato congelado (candidate.sh)
tests: pass          # pending | pass | fail
review: approved         # pending | approved | approved-with-notes | changes-requested
corrections: 1          # máximo 1
---

# GH-10/11/12 — Horario de apertura de la tienda (por defecto, por semana y efectivo)

## Objetivo
Permitir definir el horario semanal por defecto de una tienda (#10), sobrescribirlo para una semana ISO concreta
(#11) y consultar el horario efectivo de una semana (#12: override si existe, si no el defecto). Es la base sobre
la que #13–#22 validarán turnos y bloquearán semanas. Tres issues, tres fases, cada una su rama
`feature/GH-<n>-<slug>` y su PR contra `develop`, mergeadas en orden 10 → 11 → 12.

## Contexto
- Referencias vinculantes: `AGENTS.md`/`CLAUDE.md`, contexto `store` (hexagonal; casos de uso concretos `*UseCase`
  en `application/usecase`, `@Service`+`@Transactional`; puerto de salida en `domain/repository`; adaptador JPA en
  `adapter/out/jpa`; controller en `adapter/in/rest` implementando la interfaz generada de la spec), spec
  `src/main/resources/static/openapi/v1/shift-planner-api.yaml` (API First, un documento por versión, ejemplos y
  textos en inglés, `servers: /api/v1`, rutas sin versión) y `gh-8-stores-api.md`.
- Estado de `develop` (800ce93): solo `V1__init.sql` y `V2__create_stores_table.sql`. `shared/domain` tiene `Audit` y
  `PageResult`. `ArchitectureTest`: dominio sin Spring/JPA/Hibernate, application sin infrastructure, `adapter.in`
  sin `adapter.out` ni `domain.repository`, **sin ciclos entre slices de primer nivel** (`store`, `shared`, nuevo
  `schedule`...).
- `DeleteStoreUseCase` borra con `stores.delete(...)` (entidad gestionada) y deja `TODO(#13)`. Convención de TODOs
  con referencia a la issue ya existente: se reutiliza para #17 y #22.
- Dependencias de otras issues (no están en `develop` todavía):
  - #5 (`gh-5-global-error-handling`): `shared/domain/exception/{ResourceNotFoundException (404),
    BusinessRuleViolationException (409, `code` UPPER_SNAKE), DomainValidationException (400, field/code)}` y un
    handler global. Aquí se usan tal cual; a rebase hay que comprobar si `StoreNotFoundException` ya extiende
    `ResourceNotFoundException` y si el handler global produce `errors[{field, code, message}]` también para bean
    validation de los controllers nuevos. Solo si no, se añade un handler de contexto `schedule` con
    `assignableTypes` como en store.
  - #9 (employees) toma `V3`. Aquí se usan `V4` (defaults) y `V5` (overrides); el número puede desplazarse al
    rebasar (renombrar el fichero antes de abrir la PR; Flyway no admite huecos fuera de orden en CI limpia
    pero sí renumerar una migración no mergeada).
- Convención de errores de dominio existente: `code` en PascalCase de invariante (`Blank`, `InvalidCharacter`,
  `NotNull`...) para `errors[].code` de 400; los 409 usan `code` UPPER_SNAKE (de #5).

## Criterios de aceptación
- [ ] (#10) `GET /api/v1/stores/{storeId}/default-hours` devuelve siempre 7 días (lunes a domingo); tienda sin
      configuración → 7 días `closed: true`; tienda inexistente → 404.
- [ ] (#10) `PUT` reemplaza los 7 días de una vez (200 con el recurso resultante); 400 si: no son exactamente 7 días
      distintos (1–7), `opensAt >= closesAt` con día abierto, hora fuera de rejilla de 15 min o formato distinto de
      `HH:mm`, día abierto sin horas, día cerrado con horas; 404 tienda inexistente.
- [ ] (#11) `PUT/GET/DELETE /api/v1/stores/{storeId}/schedules/{year}/{week}`: PUT crea o reemplaza el override de
      la semana (mismas validaciones), GET 404 si no hay override, DELETE 204 (404 si no hay override); semana ISO
      inválida (p. ej. 53 en un año de 52 semanas, week 0 o 54) → 400; año = año ISO de la semana.
- [ ] (#12) `GET /api/v1/stores/{storeId}/weeks/{year}/{week}/effective-schedule` devuelve 7 días y
      `source: OVERRIDE | DEFAULT`; override si existe, si no el defecto (aunque no esté configurado: todo cerrado,
      `source: DEFAULT`); 404 tienda inexistente; 400 semana inválida.
- [ ] `StoreScheduleResolver` reutilizable por otros contextos, con tests unitarios de ambas ramas y un IT.
- [ ] Borrar una tienda borra sus horarios por defecto y overrides (sin 500 ni huérfanos).
- [ ] Spec OpenAPI actualizada en cada fase (generador compila, `ApiDocumentationIT` en verde);
      `ArchitectureTest` en verde; `./mvnw verify` en verde por fase.

## Decisiones
| Decisión | Elegido | Alternativa | Por qué |
|---|---|---|---|
| Contexto/paquete | Nuevo contexto `schedule` (`com.frcalderon.shiftplanner.schedule`), que depende de `store` (solo para comprobar que la tienda existe); `store` no conoce `schedule` | Dentro de `store` | `AGENTS.md` ya lista `schedule` como contexto; #13–#22 (turnos, cierres de semana) dependerán de `schedule` y no deben inflar `store`. Una sola dirección `schedule → store` cumple `contextsAreFreeOfCycles` |
| Comprobar existencia de la tienda | Los casos de uso de `schedule` llaman a `store.application.usecase.GetStoreUseCase.get(storeId)` (lanza `StoreNotFoundException` → 404) | Puerto de salida propio `StoreCatalog` + adaptador que llama a store | Una dependencia application→application entre contextos es aceptada por ArchUnit y evita un adaptador casi vacío; si se prefiere pureza se cambia por el puerto sin tocar la API |
| Borrado de tienda con horarios | FK `store_id references stores(id) on delete cascade` en ambas tablas; `store` no se toca | Caso de uso de store que invoque a `schedule` (ciclo) / evento de dominio | Cascada de BD: cero acoplamiento y atómica; los horarios son datos dependientes sin valor propio. Solo se prueba con IT (JPA no tiene la relación). #13 añadirá su propio 409 para asignaciones (FK restrict), distinto de esto |
| Value objects | `shared/domain`: `IsoWeek(int year, int week)` (fase 11). `schedule/domain`: `DayHours(DayOfWeek day, boolean closed, LocalTime opensAt, LocalTime closesAt)` y `WeeklyHours(List<DayHours>)`, `EffectiveSchedule(IsoWeek week, Source source, WeeklyHours hours)` | Todo en `shared`; ints sueltos | `IsoWeek` lo usarán shift/balance/consolidación (compartido). `DayHours`/`WeeklyHours` los consumirán otros contextos a través del resolver de `schedule`, por lo que no hace falta que sean `shared`; si #13+ los necesitan sueltos se mueven sin cambiar JSON |
| `IsoWeek` | Record con constructor validado (`week` 1–53, 53 solo si el año ISO tiene 53 semanas: `LocalDate.of(year,12,28).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)`; rango de años acotado 2000–2100 como constante); `of(LocalDate)`, `monday()`, `days()`, `compareTo` | Validar solo en el controller | Un solo lugar para la regla, Java puro (`java.time`), reutilizable; lanza `DomainValidationException(field, "InvalidIsoWeek")` → 400 |
| Representación del día | `java.time.DayOfWeek` en dominio (`getValue()` = 1 lunes, coincide con el ISO de la API); `DayOfWeek` en JPA como `smallint` 1–7 (`day_of_week`) con `check` | `int` suelto | Tipo seguro; la API y la BD siguen usando 1–7 |
| Cerrado + horas | **Rechazar**: `closed: true` con `opensAt`/`closesAt` no nulos → 400 `UnexpectedTime`; `closed: false` sin horas → 400 `Required`. La respuesta de un día cerrado siempre lleva ambas en `null` | Ignorar/normalizar las horas | Contrato estricto y sin estados ambiguos; `check` equivalente en BD. Decisión pedida por el planteamiento ("decide") |
| Códigos de validación (400, `errors[].code`) | `InvalidDayCount`, `DuplicateDay`, `Required`, `UnexpectedTime`, `InvalidTimeRange` (`opensAt >= closesAt`), `InvalidTimeGranularity` (no múltiplo de 15 min o con segundos), `InvalidTimeFormat`, `InvalidIsoWeek`; `field` tipo `days[2].opensAt` | Mensajes sin código | Coherente con el `FieldError.code` de GH-8 (frontend traduce por `code`). Mensajes en inglés fijo |
| Formato de horas | Spec: `string` con `pattern` `^([01][0-9]\|2[0-3]):[0-5][0-9]$` y ejemplo; el mapper REST parsea/formatea `HH:mm` ↔ `LocalTime` (formatter estricto, sin Jackson de `LocalTime`); la rejilla de 15 min la valida el dominio | `format: time` / `LocalTime` generado | Se controla `HH:mm` exacto (sin segundos) y se mantiene una sola fuente de verdad para la regla de 15 min |
| Cierre a medianoche | **PENDIENTE (menor)**: `opensAt < closesAt` (como pide la issue), así que el máximo de cierre es `23:45`; sin turnos nocturnos ni `24:00`. Default: seguir la issue | Admitir `24:00` / cierre al día siguiente | Si la tienda cierra a las 00:00 hay que decidirlo ahora: cambiarlo después altera el contrato |
| Forma de la API | Un schema `WeeklyHours { days: [DayHours] }` (`minItems`=`maxItems`=7) para PUT y respuesta; `DayHours { dayOfWeek, closed, opensAt, closesAt }`; respuesta efectiva `EffectiveSchedule { year, week, source, days }`; tags `Default hours`, `Week schedules`, `Effective schedule` (una interfaz generada por tag). Los 7 días se devuelven ordenados lunes→domingo; el PUT acepta cualquier orden | Mapa por día | Coincide con la issue; la validación de "7 distintos" se hace en dominio (`InvalidDayCount`/`DuplicateDay`) además de `minItems/maxItems` |
| Códigos HTTP | PUT 200 con cuerpo (como PUT de stores); DELETE 204; DELETE/GET de override inexistente 404 (`StoreScheduleNotFoundException extends ResourceNotFoundException`); sin `Location` | PUT 204 / DELETE idempotente | Consistencia con GH-8 |
| Persistencia | Siempre 7 filas por (tienda) o por (tienda, año, semana), también para días cerrados (`closed boolean not null`, `opens_at`/`closes_at` `time` null). PK compuesta `(store_id, day_of_week)` y `(store_id, year, week_number, day_of_week)`. `check`: día 1–7, `week_number` 1–53, cerrado ⇔ horas nulas, `opens_at < closes_at`, minutos múltiplos de 15 y segundos 0. Reemplazo = **upsert** de las 7 filas (`insert … on conflict do update`, orden fijo por día) en la transacción del caso de uso | Delete + insert / JPA `saveAll` (merge) | Delete+insert y merge pueden dar violación de PK en PUT concurrentes (500). El upsert ordenado es atómico y sin deadlock. Entidades JPA con `@EmbeddedId` solo para lectura; el upsert nativo vive en el adaptador |
| Auditoría | Sin `Audit` en estas tablas en v1 (son hijos de valor del agregado tienda, sin `version`) | `Audit` con created/updated by/at | JPA Auditing no actúa sobre upserts nativos; se puede añadir columnas después sin romper el contrato. Se anota por si el usuario la quiere |
| Concurrencia optimista (`If-Match`) en PUT/DELETE | **PENDIENTE (usuario).** Recomendado: **sin `If-Match` en v1 (último gana)**: PUT es un snapshot completo idempotente, no hay una fila única con `version` (el defecto "no configurado" es virtual) y el riesgo real —un cambio que choque con turnos— lo cubrirá la validación transaccional de #17 y el bloqueo de #22 | `If-Match` obligatorio como en stores, con tabla cabecera (`store_default_hours_header(store_id, version)` / por semana) y versión 0 = "no configurado" | La convención de GH-8 aplica a recursos editables, pero aquí exigiría una tabla cabecera que no está en el modelo de las issues. Ojo: pasar luego a `If-Match` obligatorio sería un cambio incompatible (428) en v1; añadirlo *opcional* después es compatible. Si el usuario quiere el patrón de stores, el coste es una migración y un cambio de spec en cada fase 10 y 11 |
| Resolver | `StoreScheduleResolver` en `schedule/application/service` (colaborador reutilizable, no caso de uso HTTP): `resolve(UUID storeId, IsoWeek week)` → `EffectiveSchedule`; no comprueba existencia de tienda (el que lo llama ya la validó). `GetEffectiveScheduleUseCase` = comprobar tienda + resolver. Lee override y defecto con puertos separados | Resolver en dominio puro con ambos repos | Necesita puertos (BD) ⇒ application; los otros contextos lo inyectan sin tocar persistencia |
| Puntos de extensión para #17/#22 | Toda escritura pasa por tres casos de uso (`ReplaceDefaultHoursUseCase`, `ReplaceWeekScheduleUseCase`, `DeleteWeekScheduleUseCase`); en cada uno, `// TODO(#17)` (rechazar si choca con turnos; el cambio del defecto afecta a todas las semanas futuras sin override) y `// TODO(#22)` (semana bloqueada) justo antes de guardar, como el `TODO(#13)` de `DeleteStoreUseCase`. El resolver devuelve `source` para que #17/#22 decidan | Puerto `ScheduleChangeGuard` vacío ahora | Evita código especulativo; hay un único sitio por operación donde insertar el guard (puerto) cuando exista su implementación |
| Handler de errores | Handler global de #5; sin `ScheduleExceptionHandler` salvo que a rebase el global no dé `errors[]` para bean validation | Handler por contexto desde ya | Menos código; se verifica al rebasar |
| Nombres de rutas/Spec | `/stores/{storeId}/default-hours`, `/stores/{storeId}/schedules/{year}/{week}`, `/stores/{storeId}/weeks/{year}/{week}/effective-schedule`; `year` integer, `week` integer 1–53 (min/max en la spec ⇒ bean validation 400) | `{id}` | `storeId` por claridad (los paths de stores usan `{id}` para su propio recurso) |

## Plan
### Fase 1 (issue #10) — Horario semanal por defecto de la tienda
Rama `feature/GH-10-store-default-hours`. Primera de tres; se mergea antes que #11.
- Riesgo: medium (migración nueva, contexto nuevo, contrato nuevo público; ArchUnit entre contextos)
- Ficheros previstos (bajo `src/main/java/com/frcalderon/shiftplanner/` salvo indicación):
  - `src/main/resources/db/migration/V4__create_store_default_hours.sql` (número sujeto a rebase por #9=V3)
  - `schedule/domain/{DayHours, WeeklyHours}.java`; `schedule/domain/exception/` (si hace falta alguna propia; los 400 usan `DomainValidationException` de #5); `schedule/domain/repository/StoreDefaultHoursRepository.java` (`findByStoreId(UUID)` → `Optional<WeeklyHours>`, `replace(UUID, WeeklyHours)`)
  - `schedule/application/usecase/{GetDefaultHoursUseCase, ReplaceDefaultHoursUseCase}.java` (get: tienda existe → hours o `WeeklyHours.allClosed()`)
  - `schedule/infrastructure/adapter/out/jpa/{StoreDefaultHoursJpaEntity, StoreDefaultHoursId, StoreDefaultHoursJpaRepository, StoreDefaultHoursJpaAdapter, StoreDefaultHoursJpaMapper}.java` (upsert nativo)
  - `schedule/infrastructure/adapter/in/rest/{DefaultHoursController, ScheduleRestMapper}.java` (`implements DefaultHoursApi`)
  - Spec: paths, tag, schemas `WeeklyHours`, `DayHours`, parámetro `storeId`, ejemplos
  - Tests: `schedule/domain/{DayHoursTest, WeeklyHoursTest}`, `schedule/application/usecase/{GetDefaultHoursUseCaseTest, ReplaceDefaultHoursUseCaseTest}`, `schedule/infrastructure/adapter/in/rest/DefaultHoursControllerTest`, `schedule/infrastructure/adapter/out/jpa/StoreDefaultHoursJpaAdapterIT`, `schedule/DefaultHoursApiIT`; actualizar `AGENTS.md` (contexto `schedule`) y `README.md` si lista endpoints
- Tests que la demuestran: dominio (7 días exactos y distintos, abierto/cerrado, `opensAt<closesAt`, rejilla de 15 min incl. `09:07` y segundos, cerrado con horas, abierto sin horas, orden de entrada irrelevante); casos de uso con Mockito (tienda inexistente → `StoreNotFoundException`, sin configuración → 7 cerrados, replace guarda); `@WebMvcTest` (200/400 con `errors[].field/code`/404, `HH:mm` mal formado, 6 u 8 días); IT contra PostgreSQL real: ciclo GET (vacío) → PUT → GET → PUT otro → GET, 404 tienda inexistente, `check` de BD rechaza datos inválidos insertados a mano, PUT concurrentes sin 500, borrar tienda borra sus filas (cascada), aislamiento entre tiendas; `ArchitectureTest` en verde (`schedule → store` sin ciclo)
- [x] Migración `store_default_hours` (FK cascade, PK compuesta, checks)
- [x] Dominio `DayHours`/`WeeklyHours` (Java puro, validación en constructores)
- [x] Puerto + adaptador JPA con upsert ordenado; entidad sin salir del paquete
- [x] Casos de uso con `TODO(#17)`/`TODO(#22)` marcados
- [x] Spec + controller + mapper (`HH:mm`); sin handler propio salvo necesidad (ver Decisiones)
- [x] `AGENTS.md` (estructura: contexto `schedule`) actualizado
- [x] `./mvnw verify` en verde. Hecho cuando: criterios #10 verificados en IT y spec validada por el generador

### Fase 2 (issue #11) — Override de horario por semana ISO
Rama `feature/GH-11-store-week-schedule`. Parte de `develop` con #10 mergeada.
- Riesgo: medium (migración, `IsoWeek` compartido, tres operaciones nuevas)
- Ficheros previstos:
  - `src/main/resources/db/migration/V5__create_store_schedules.sql` (número sujeto a rebase)
  - `shared/domain/IsoWeek.java` + `shared/domain` test `IsoWeekTest`
  - `schedule/domain/exception/StoreScheduleNotFoundException.java`; `schedule/domain/repository/StoreScheduleRepository.java` (`find(UUID, IsoWeek)`, `replace(UUID, IsoWeek, WeeklyHours)`, `delete(UUID, IsoWeek)` → boolean/void según adaptador)
  - `schedule/application/usecase/{GetWeekScheduleUseCase, ReplaceWeekScheduleUseCase, DeleteWeekScheduleUseCase}.java`
  - `schedule/infrastructure/adapter/out/jpa/{StoreScheduleJpaEntity, StoreScheduleId, StoreScheduleJpaRepository, StoreScheduleJpaAdapter, StoreScheduleJpaMapper}.java`
  - `schedule/infrastructure/adapter/in/rest/WeekScheduleController.java` (`implements WeekSchedulesApi`); spec: paths con `year`/`week`, respuesta `WeekSchedule { year, week, days }` o reutilizando `WeeklyHours` (preferible: `WeekScheduleResponse` con `year`, `week` y `days`)
  - Tests: `IsoWeekTest`, casos de uso, `WeekScheduleControllerTest`, `StoreScheduleJpaAdapterIT`, `WeekScheduleApiIT`
- Tests que la demuestran: `IsoWeekTest` (2020 y 2026 tienen 53 semanas; 2021–2025 y 2027 tienen 52 → `53` inválido; week 0/54; frontera de año: 2024-12-30 es 2025-W01, 2021-01-03 es 2020-W53; `monday()`/`days()`); dominio compartido reutilizado (las mismas reglas de #10); casos de uso (404 tienda, 404 override inexistente en GET y DELETE, PUT crea y reemplaza); `@WebMvcTest` (200/204/400 semana inválida con `field: week`, `code: InvalidIsoWeek`, 404); IT: PUT → GET → PUT otro → DELETE → GET 404, semana 53 válida en año largo e inválida en año corto (400), overrides independientes por tienda/semana/año, PUT concurrentes, cascada al borrar tienda, un override no altera `default-hours`
- [x] `IsoWeek` en `shared/domain` (Java puro, sin dependencia de contextos)
- [x] Migración `store_schedules` (FK cascade, PK `(store_id, year, week_number, day_of_week)`, mismos checks)
- [x] Persistencia y casos de uso; reutilizar `WeeklyHours` y el mapper de horas de la fase 1
- [x] Controller + spec (3 operaciones, ejemplos, respuestas `BadRequest`/`NotFound` comunes)
- [x] `TODO(#17)`/`TODO(#22)` en `ReplaceWeekScheduleUseCase` y `DeleteWeekScheduleUseCase`
- [x] `./mvnw verify` en verde. Hecho cuando: criterios #11 verificados en IT

### Fase 3 (issue #12) — Horario efectivo de la semana y `StoreScheduleResolver`
Rama `feature/GH-12-effective-schedule`. Parte de `develop` con #10 y #11 mergeadas. Sin migración.
- Riesgo: low (solo lectura sobre lo ya persistido; nuevo endpoint y servicio reutilizable)
- Ficheros previstos:
  - `schedule/domain/EffectiveSchedule.java` (con enum `Source { OVERRIDE, DEFAULT }`)
  - `schedule/application/service/StoreScheduleResolver.java`
  - `schedule/application/usecase/GetEffectiveScheduleUseCase.java`
  - `schedule/infrastructure/adapter/in/rest/EffectiveScheduleController.java` (`implements EffectiveScheduleApi`); spec: path, schema `EffectiveSchedule` con `source` enum
  - Tests: `schedule/application/service/StoreScheduleResolverTest`, `GetEffectiveScheduleUseCaseTest`, `EffectiveScheduleControllerTest`, `schedule/EffectiveScheduleApiIT`
- Tests que la demuestran: resolver rama OVERRIDE (no consulta el defecto), rama DEFAULT con defecto configurado, rama DEFAULT sin configuración (7 cerrados); caso de uso (404 tienda; 400 semana inválida); `@WebMvcTest` (200 con `source`, 400, 404); IT: sin nada → DEFAULT/todo cerrado; con defecto → DEFAULT con sus horas; con override → OVERRIDE; borrar el override vuelve a DEFAULT; otra semana no se ve afectada; cambiar el defecto no altera una semana con override
- [x] Resolver + caso de uso + endpoint + spec
- [x] Documentar en `AGENTS.md` que otros contextos usan `StoreScheduleResolver` (no los repositorios de `schedule`)
- [x] `./mvnw verify` en verde. Hecho cuando: criterios #12 verificados (unit en ambas ramas + IT)

### Riesgos transversales
- **Migraciones** (medium): dos tablas nuevas y vacías, sin expand/contract; reversión con migración compensatoria (`drop table`). Numeración V4/V5 provisional por #9 (V3); renumerar al rebasar y no editar una migración ya mergeada. Cada fase rebasa sobre `develop` antes de abrir PR.
- **Contrato de API** (medium): nuevo y público en v1; sobre todo `If-Match` (decisión pendiente: añadirlo luego como obligatorio rompería) y el cierre a medianoche.
- **ArchUnit**: `schedule → store` es válido; cualquier import de `schedule` desde `store` (p. ej. para el borrado) rompe `contextsAreFreeOfCycles`; por eso la cascada es de BD. `shared` no puede importar `store`/`schedule` (IsoWeek solo usa `java.time`).
- **Concurrencia**: PUTs simultáneos sobre el mismo recurso → upsert ordenado (sin 500, último gana); IT lo demuestra. Sin `If-Match` no hay detección de actualización perdida (ver Decisiones).
- **Integridad**: la FK protege de la carrera "tienda borrada entre la comprobación y el upsert" (daría 500 residual, aceptable por improbable; anotar si preocupa).
- **Tests de IT existentes**: limpian con `truncate`; verificar que siguen aislados con las FK nuevas (`truncate ... cascade`).
- **Compatibilidad hacia atrás**: sin datos previos; los endpoints nuevos no afectan a los de stores.
- **Futuro (#17/#22)**: un cambio del defecto afecta a todas las semanas sin override, así que el guard de #17 debe consultar turnos de semanas futuras; está anotado en los casos de uso.
- **Rendimiento**: 7 filas por recurso; consultas por PK; despreciable.

### Preguntas abiertas (para el usuario)
1. `If-Match`/concurrencia optimista en PUT de horarios: recomendado sin ella en v1 (último gana); alternativa, patrón de stores con tabla cabecera. Decide ahora porque endurecerlo después es incompatible.
2. Cierre a medianoche: `opensAt < closesAt` limita el cierre a `23:45`; confirmar que no hay tiendas que cierren a las 00:00 o más tarde.

## Desviaciones fase 1 (#10)
- Adaptado a #5 real: `InvalidScheduleException extends DomainValidationException`; se añade `ScheduleExceptionHandler`
  (vacío, `@Order(CONTEXT_ORDER)`, `assignableTypes = DefaultHoursController`) porque `AGENTS.md` pide uno por contexto
  (el global ya traduce 400/404 por sí solo). Las fases 2 y 3 deben añadir sus controllers a `assignableTypes`.
- Spec sin `pattern` en `opensAt`/`closesAt` ni `minItems/maxItems` en `days` (AGENTS: la spec solo lleva obligatoriedad y
  longitudes simples): el formato `HH:mm` lo valida el mapper (`InvalidTimeFormat`) y los 7 días el dominio
  (`InvalidDayCount`), para que `errors[].code` sea siempre el del dominio.
- Un `dayOfWeek` fuera de 1–7 lo rechaza bean validation (`Min`/`Max`, campo `days[i].dayOfWeek`).
- Los ITs existentes de store pasan a `truncate table stores cascade` (FK nueva).
- Migración `V4__create_store_default_hours.sql` (V3 reservada para #9). Tags/schemas/ejemplos de la spec añadidos al final
  de cada bloque (`Default hours`, `StoreIdPath`, `DayHours`, `WeeklyHours`) para facilitar el rebase con #9.
- `AGENTS.md` actualizado (convención del contexto `schedule`); no hay `README` con endpoints que tocar.

## Desviaciones fase 2 (#11)
- Spec sin `minimum`/`maximum` en `year`/`week` (AGENTS): `IsoWeek` valida año 1-9999 (sin límite inventado; corrección de la revisión) y semana 1-53/52 en el dominio y
  todo error sale como `InvalidIsoWeek` (campo `week` o `year`). El controller construye `IsoWeek` antes de mapear el body,
  así que una semana inválida da 400 antes que cualquier error del body.
- Respuesta `WeekScheduleResponse { year, week, days }`; el PUT reutiliza `WeeklyHours`. Columna `iso_year` (en vez de `year`).
- `IsoWeek` incluye solo `of(LocalDate)` y `monday()`; sin `days()`/`compareTo` (no hacen falta aún).
- `WeekScheduleController` añadido a `assignableTypes` de `ScheduleExceptionHandler`.
- `DeleteWeekScheduleUseCase` lleva también los `TODO(#17)`/`TODO(#22)`.

## Desviaciones fase 3 (#12)
- `GetEffectiveScheduleUseCase` y el controller siguen el plan; `EffectiveScheduleController` añadido a
  `assignableTypes` de `ScheduleExceptionHandler`. `StoreScheduleResolver` queda en `schedule/application/service`
  (dependencia `planning → schedule` sin ciclo); sin ArchUnit adicional.
- Respuesta `EffectiveScheduleResponse { year, week, source, days }`. `AGENTS.md` documenta el uso del resolver.

## Recibo de revisión
<Lo rellena receipt-review: una por fase/PR.>

## Registro
- 2026-12-07 — Creado y planificado (3 fases, una por issue: #10 → #11 → #12). `plan_approved: no`; pendientes dos preguntas abiertas.
- 2026-12-07 — Fase 1 (#10) implementada sobre develop 42f0d97 (incluye #5); `./mvnw test` 130 OK y `./mvnw verify` 60 IT OK. Sin commit.
- 2026-12-07 — Fase 2 (#11) implementada sobre develop a5aa508; `./mvnw verify` 241 tests + 97 IT OK. Sin commit.
- 2026-12-07 — Corrección acotada fase 2: `IsoWeek` acepta años 1-9999 (antes 2000-2100); spec y tests actualizados; `monday()` de 2020-W53 ya cubierto.
- 2026-12-07 — Fase 3 (#12) implementada sobre develop 1bff8b6; `./mvnw verify` 253 tests + 102 IT OK. Sin commit.

## Decisiones del usuario (2026-12-07)
- PUT de horarios por defecto y de semana **sin If-Match** (gana el último). Se podrá añadir opcional más adelante.
- Cierre máximo 23:45 (`opensAt < closesAt` estricto): sin `24:00` ni horarios nocturnos.

## Recibo de revisión — fase 1 (#10)
- Candidato `05d2e171a128ed80` (base `42f0d97`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes.
- Notas aceptadas sin cambio: hueco V3 (se mergea #9 antes y se renumera si hace falta); `InvalidTimeRange` se reporta en `closesAt` (mantener en #11/#12); carrera tienda borrada → 500 improbable; el mapper depende de bean validation previa.
- Tests: 130 unit + 60 IT en verde.
- Rebasado sobre develop con #9 (06ee239): conflicto solo en la spec, resuelto solo con adiciones; nuevo candidato `16b047d89b11d1d2`; 204 unit + 84 IT en verde.

## Recibo de revisión — fase 2 (#11)
- Candidato `77ff1a1f9c3781cc` (base `a5aa508`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes.
- Corrección única: `IsoWeek` acepta años 1–9999 (se quita el límite inventado 2000–2100); verificada por el orquestador. Candidato final `3114c5b8c35a7add`.
- Notas aceptadas: el check de BD permite semana 53 en años cortos (lo impide el dominio); PUT reemplaza vía 7 upserts (acoplado a WeeklyHours = 7 días); DELETE sin override → 404.
- Tests: 244 unit + 97 IT.

## Recibo de revisión — fase 3 (#12)
- Candidato `387b80424c399e03` (base `1bff8b6`), revisión sonnet riesgo low: approved, sin bloqueantes.
- Rebasado sobre develop `0d6b211` (#20).
- Tests: 276 unit + 116 IT (`./mvnw clean verify` en verde).
- Tras la revisión, rebase automático sobre `0d6b211` sin conflictos. El orquestador verificó que el cambio es equivalente al revisado (solo la spec coincide con develop y su diff es solo de adiciones; la única línea borrada es el `assignableTypes` del handler ya revisado). El hash cambia porque `git diff --binary` incluye los blobs base. Nuevo candidato `cb7c5a205adab9a9` (base `0d6b211`). Tests: 276 unit + 116 IT.

- 2026-12-08 — Cerrado: todas las issues del documento mergeadas en develop.
