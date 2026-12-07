---
slug: gh-5-global-error-handling
state: closed  # draft | planned | implementing | checking | ready | closed | needs-decision
size: L                 # S | M | L
risk: medium            # low | medium | high
plan_approved: yes       # yes cuando el usuario aprueba el plan
base: 800ce937353a6f0724e575cac4a7c1e14a39ec01
candidate: 4e848a12ef2c279a # hash del candidato congelado (candidate.sh)
tests: pass             # pending | pass | fail
review: approved  # pending | approved | approved-with-notes | changes-requested
corrections: 1          # máximo 1
---

# GH-5 — Manejo global de errores con ProblemDetail

## Objetivo
Que toda respuesta de error de la API sea `application/problem+json` (RFC 9457, antes 7807) con un formato
estable y documentado, también para lo que no pasa por un controller de contexto (ruta inexistente, 405, 415,
406, JSON mal formado, errores inesperados), sin filtrar trazas ni mensajes internos. Dar a los contextos
futuros (employee, shift, schedule, balance...) una base común para "no encontrado" (404) y "regla de negocio
violada" (409 con `code` estable y propiedades extra), sin romper el handler por contexto de GH-8.

## Contexto
- Issue: https://github.com/frcalderon/shift-planner-backend/issues/5 (redactada antes de las convenciones
  actuales). Decisión vinculante del usuario: se mantienen los handlers por contexto; #5 añade un handler
  genérico de menor precedencia, la base común en `shared/domain`, documentación en README y componentes
  reutilizables en la spec.
- Handler actual: `store/infrastructure/adapter/in/rest/StoreExceptionHandler.java` —
  `@RestControllerAdvice(assignableTypes = StoreController.class)`, extiende `ResponseEntityExceptionHandler`
  (REEH), sin `@Order`. Mapea `StoreNotFoundException` → 404 (`detail` = mensaje), `OptimisticLockingFailureException`
  → 412, `InvalidStoreException` → 400 con `errors[{field,code,message}]` y `detail` "Invalid request content.",
  `MissingRequestHeaderException(If-Match)` → 428, y sobrescribe `handleMethodArgumentNotValid` /
  `handleHandlerMethodValidationException` para añadir `errors[]` (`code` = último código del error).
- Excepciones de dominio: `store/domain/exception/{StoreNotFoundException(UUID), InvalidStoreException(field, code, message)}`,
  ambas `RuntimeException` puras.
- `shared/domain` solo tiene `Audit` y `PageResult`; no hay `shared/infrastructure/adapter/in/rest` escrito a mano
  (allí solo vive el código generado `...rest.v1.{api,model}`).
- Hoy, lo que no lanza un controller de store (405, 415/406 sin handler, ruta inexistente) acaba en
  `DefaultHandlerExceptionResolver` → `/error` → `BasicErrorController` (JSON de Boot, no problem+json).
  `spring.mvc.problemdetails.enabled` no está activo (y debe seguir así: su advice se desactiva si existe un
  bean REEH).
- Spec: `src/main/resources/static/openapi/v1/shift-planner-api.yaml` ya tiene `ProblemDetail`,
  `ValidationProblemDetail`, `FieldError` y respuestas `BadRequest`, `NotFound`, `PreconditionFailed`,
  `PreconditionRequired` (ambas con `application/problem+json` y `application/json`), `type: about:blank`.
  El generador (interfaceOnly, `useResponseEntity`) genera modelos para todos los schemas de `components`.
- `ArchitectureTest`: dominio sin Spring/JPA/Hibernate ni dependencias de application/infrastructure; sin ciclos
  entre slices de primer nivel (`shared` no puede depender de `store`).
- `@WebMvcTest(StoreController.class)` carga todos los `@ControllerAdvice` del escaneo → `StoreControllerTest`
  cargará también el handler global y sirve para probar la precedencia.
- Hilos virtuales activados; `spring.web.locale: en` fijo.

## Criterios de aceptación
- [ ] Error inesperado (cualquier excepción no mapeada, desde un controller o no) → 500
      `application/problem+json` con `detail` genérico, sin traza, sin mensaje ni clase de la excepción; se
      registra en el log del servidor con la traza (ERROR).
- [ ] Ruta inexistente → 404 problem+json; método no soportado → 405 (con `Allow`); media type no soportado → 415;
      `Accept` no aceptable → 406; JSON mal formado → 400; todo problem+json vía el handler genérico.
- [ ] `shared/domain` ofrece una base para "no encontrado" → 404 y para "regla de negocio violada" → 409 con
      `code` estable (UPPER_SNAKE_CASE, p. ej. `SHIFT_OVERLAP`) y propiedades extra opcionales serializadas como
      miembros de extensión del ProblemDetail; Java puro (ArchUnit en verde).
- [ ] Errores de validación (bean validation y validación de dominio) → 400 con `errors[{field,code,message}]`,
      formateado en un único sitio compartido.
- [ ] Los handlers de contexto tienen precedencia sobre el genérico (orden explícito, verificado por test y por
      regla ArchUnit).
- [ ] `StoreExceptionHandler` reutiliza las piezas comunes sin cambiar su comportamiento observable:
      `StoreControllerTest` y `StoreApiIT` pasan sin modificar sus aserciones existentes.
- [ ] Cada mapeo cubierto por un test.
- [ ] README documenta el formato del cuerpo de error (sección propia).
- [ ] Spec v1 con componentes reutilizables: `BusinessProblemDetail` (con `code`), respuestas `Conflict` e
      `InternalServerError`.
- [ ] Punto de extensión para 401/403 descrito (sin implementar seguridad).

## Decisiones
| Decisión | Elegido | Alternativa | Por qué |
|---|---|---|---|
| Estructura de handlers | Clase abstracta `shared.infrastructure.adapter.in.rest.ApiExceptionHandler extends ResponseEntityExceptionHandler` con lo común (formato `errors[]`, mapeo de las excepciones base de `shared/domain`); `GlobalExceptionHandler` (sin `assignableTypes`) la extiende y añade el 500 catch-all; los handlers de contexto la extienden y solo añaden lo suyo | Handlers de contexto como advice plano (sin REEH) y todo lo de Spring MVC en el global | Mantiene la convención de GH-8 ("extiende REEH") y cada contexto sigue resolviendo por completo sus errores; el código compartido vive una sola vez. Con advice plano habría menos herencia, pero se cambia la convención y se depende del *fall-through* entre advices para validación |
| Precedencia | Constante `ApiExceptionHandler.CONTEXT_ORDER = 0` → `@Order(CONTEXT_ORDER)` en cada handler de contexto; `@Order(Ordered.LOWEST_PRECEDENCE)` en el global. Regla ArchUnit nueva: toda clase `@RestControllerAdvice` debe llevar `@Order` | Sin `@Order` (empate) / `Ordered` en la base | Sin orden explícito el empate es indefinido y el catch-all del global podría capturar `InvalidStoreException` desde `StoreController` (→ 500). La regla evita que un contexto nuevo lo olvide |
| Dónde se traducen las excepciones base de `shared/domain` | En `ApiExceptionHandler` (heredado por global y contexto) | Solo en el global (por *fall-through*) / en cada contexto | Un único método; funciona igual se resuelva en el advice de contexto o en el global |
| Base "no encontrado" | `shared.domain.exception.ResourceNotFoundException` (abstracta, `RuntimeException`, mensaje) → 404, `detail` = mensaje. `StoreNotFoundException` pasa a extenderla y se elimina su método en `StoreExceptionHandler` | Clase concreta con `resourceType` + `id` | Mismo cuerpo que hoy (sin campos nuevos) → no cambia el contrato de store; el mensaje ya identifica el recurso |
| Base "regla de negocio" | `shared.domain.exception.BusinessRuleViolationException` (abstracta) con `code()` (validado `^[A-Z][A-Z0-9_]*$`) y `properties()` (`Map<String,Object>` inmutable, copia defensiva, prohíbe claves reservadas `type,title,status,detail,instance,code,errors`) → 409 con `detail` = mensaje, `code` y cada propiedad como miembro de extensión en la raíz | Propiedades anidadas bajo `context`/`data` | RFC 9457 define miembros de extensión en la raíz; clientes leen `code` + campos con nombre propio (p. ej. `conflictingShiftIds`) |
| Formato de `code` de negocio | UPPER_SNAKE_CASE (`SHIFT_OVERLAP`, `WEEK_CLOSED`, `EMPLOYEE_EMAIL_TAKEN`) | PascalCase como `FieldError.code` (`NotNull`, `Blank`) | Ejemplos de la issue; `FieldError.code` sigue siendo el nombre de la constraint/invariante y no cambia (son espacios distintos, se documenta en README) |
| Validación de dominio compartida | `shared.domain.exception.DomainValidationException(field, code, message)` → 400 con `errors[]` (mismo cuerpo que hoy `InvalidStoreException`); `InvalidStoreException` la extiende y se elimina su método en el handler de store | Dejar `InvalidStoreException` mapeada solo en store | Todos los contextos tendrán invariantes de campo; mismo cuerpo exacto → sin cambio observable |
| `type` / `title` | `type: about:blank`, `title` = frase del status (como GH-8) | URIs de tipo propias (`https://.../problems/shift-overlap`) | Coherente con lo ya publicado; el discriminador estable es `code` |
| 500 sin filtraciones | `@ExceptionHandler(Exception.class)` en el global: `detail` fijo "An unexpected error occurred.", log ERROR con método, URI y traza (`@Slf4j`, solo infraestructura). No se activa `server.error.include-*` | Incluir un id de correlación en el cuerpo | Cumple la issue sin añadir trazabilidad que aún no existe (se puede añadir luego sin romper el contrato) |
| Errores fuera de Spring MVC (filtros) | Fuera de alcance: siguen por `/error` de Boot (sin traza por defecto). Se documenta | `ErrorAttributes`/`ErrorController` propio que emita problem+json | Hoy no hay filtros propios; con seguridad (#27/#28) los 401/403 se escriben en el entry point / access denied handler |
| Punto de extensión 401/403 | Sin código ahora. En #27/#28: `AuthenticationEntryPoint` y `AccessDeniedHandler` escriben el mismo formato problem+json, y `GlobalExceptionHandler` añade handlers explícitos para `AuthenticationException` → 401 y `AccessDeniedException` → 403 (si no, el catch-all convertiría las denegaciones de `@PreAuthorize` en 500). Se deja anotado en "Riesgos" y en AGENTS.md | Crear ya un `ProblemDetailResponseWriter` reutilizable | YAGNI: las clases de Spring Security aún no están en el classpath |
| Componentes de spec | Añadir schema `BusinessProblemDetail` (`allOf` `ProblemDetail` + `code` requerido; propiedades extra descritas en `description`, sin `additionalProperties`), respuestas `Conflict` e `InternalServerError` (ambas con `application/problem+json` y `application/json`, ejemplos), y referenciar `500` en las operaciones existentes de stores. 405/415/406 se documentan en README, no por operación | Declarar `additionalProperties: true` / añadir 405/415/406 a cada operación | `additionalProperties` con `allOf` hace que el generador produzca clases raras (extienden `HashMap`); 405/415/406 por operación es ruido |
| Tests del handler genérico | Unidad con `MockMvcBuilders.standaloneSetup(fixtureController).setControllerAdvice(...)` y un controller de prueba en el propio test | `@WebMvcTest` con un `@RestController` de prueba | Un `@RestController` en `src/test` lo recogería el escaneo de componentes de todos los `@SpringBootTest` (`*IT`); standalone no contamina |

No hay decisiones `PENDIENTE`: todas encajan en la decisión vinculante del usuario o siguen la convención existente.

## Plan

### Fase 1 — Base compartida, handler genérico y refactor de store sin cambio observable
- Riesgo: medium (precedencia entre advices; el catch-all puede ocultar errores si el orden falla)
- Ficheros previstos:
  - `shared/domain/exception/{ResourceNotFoundException, BusinessRuleViolationException, DomainValidationException}.java`
  - `shared/infrastructure/adapter/in/rest/{ApiExceptionHandler, GlobalExceptionHandler}.java`
  - `store/domain/exception/{StoreNotFoundException, InvalidStoreException}.java` (extienden las bases; mismas firmas y mensajes)
  - `store/infrastructure/adapter/in/rest/StoreExceptionHandler.java` (extiende `ApiExceptionHandler`, `@Order(CONTEXT_ORDER)`; conserva 412, 428 y nada más)
  - `src/test/java/.../ArchitectureTest.java` (regla: `@RestControllerAdvice` ⇒ `@Order`)
- Tests que la demuestran:
  - Unidad `shared/domain/exception/BusinessRuleViolationExceptionTest`: `code` inválido rechazado, propiedades inmutables, claves reservadas rechazadas, `null` → mapa vacío.
  - Unidad `shared/infrastructure/adapter/in/rest/GlobalExceptionHandlerTest` (standalone MockMvc + controller de prueba): 500 sin mensaje/traza (excepción con mensaje "secret" no aparece en el cuerpo) y content-type problem+json; 409 con `code` y propiedades extra en la raíz; 404 desde `ResourceNotFoundException`; 400 `errors[]` desde `DomainValidationException` y desde `@Valid`; 400 JSON mal formado; 405 con `Allow`; 415; 406.
  - Slice `StoreControllerTest` (existente, sin cambiar aserciones) + casos nuevos: excepción inesperada del caso de uso → 500 problem+json sin mensaje (demuestra que el global actúa detrás del de contexto); `InvalidStoreException`/404 siguen igual con ambos advices cargados (precedencia).
  - `ArchitectureTest` con la regla nueva.
  - IT existentes `StoreApiIT`, `StoreJpaAdapterIT` sin cambios.
- Verificación: `./mvnw test` y `./mvnw verify` (requiere Docker)
- [x] Excepciones base en `shared/domain/exception` (Java puro)
- [x] `ApiExceptionHandler` (validación `errors[]` movida desde store, 404/409/400 de las bases) y `GlobalExceptionHandler` (catch-all 500 + log)
- [x] Refactor de `StoreExceptionHandler` y de las excepciones de store
- [x] Regla ArchUnit de `@Order`
- [x] Tests listados en verde

### Fase 2 — Contrato, documentación y verificación extremo a extremo
- Riesgo: low (solo documentación de contrato y un IT; la spec no cambia el código generado de los endpoints)
- Ficheros previstos:
  - `src/main/resources/static/openapi/v1/shift-planner-api.yaml` (`BusinessProblemDetail`, `Conflict`, `InternalServerError`, ejemplos, `500` en operaciones de stores)
  - `README.md` (sección "Errors": formato, tabla status → cuándo, `errors[]` vs `code` de negocio, ejemplos 400/409/500, garantías: sin trazas, mensajes en inglés, `code` estable)
  - `AGENTS.md` (convención de errores: base `ApiExceptionHandler`, `@Order(CONTEXT_ORDER)` obligatorio, excepciones base de `shared/domain`, nota 401/403 para #27/#28; quitar "Más adelante habrá un handler genérico (#5)")
  - `src/test/java/.../shared/infrastructure/adapter/in/rest/ErrorHandlingIT.java`
- Tests que la demuestran:
  - IT `ErrorHandlingIT` (`@IntegrationTest`, RANDOM_PORT, `RestTestClient`): `GET /api/v1/does-not-exist` → 404 problem+json; `PATCH /api/v1/stores` → 405 problem+json; `POST /api/v1/stores` con `Content-Type: text/plain` → 415; `/actuator/health` sigue 200 (el catch-all no interfiere).
  - Build (`generate-sources`) sin errores con la spec nueva; Swagger UI sigue sirviendo la spec (comprobación manual opcional con `spring-boot:run`).
- Verificación: `./mvnw verify` (requiere Docker)
- [x] Spec con componentes reutilizables
- [x] README y AGENTS.md
- [x] `ErrorHandlingIT` en verde

## Riesgos
- **Precedencia de advices**: si un handler de contexto queda sin `@Order` o con el mismo orden que el global, el
  catch-all puede resolver antes y devolver 500 en errores de negocio. Mitigación: constante + regla ArchUnit +
  casos en `StoreControllerTest`.
- **Cambio de contrato (aditivo)**: 405/415/406/404-de-ruta pasan de JSON de Boot (`/error`) a problem+json; el
  500 también. Store no cambia. Documentarlo en README; es comportamiento nuevo, no ruptura para el frontend
  (aún no consume esos casos).
- **Seguridad (#27/#28)**: el catch-all capturaría `AccessDeniedException`/`AuthenticationException` lanzadas desde
  métodos (→ 500). Debe resolverse al introducir Spring Security con handlers explícitos (ver Decisiones).
- **406 al renderizar un ProblemDetail**: con un `Accept` no compatible Spring cae a problem+json; el test fija el
  status, no un cuerpo concreto.
- **Generador OpenAPI**: schemas nuevos generan modelos no usados en `shared...rest.v1.model` (inofensivo);
  evitar `additionalProperties` en `allOf`.
- Sin migraciones de BD, sin concurrencia ni rendimiento relevantes; hilos virtuales no afectan (sin `synchronized`).

## Recibo de revisión
<Lo rellena receipt-review: base, candidato, riesgo, veredicto, hallazgos, corrección.>

## Registro
- 2026-12-07 — Creado y planificado (worktree `gh-5`, rama `feature/GH-5-global-error-handling`, base `800ce93`). Pendiente aprobación del plan.
- 2026-12-07 — Fase 1 implementada (bases en shared/domain, ApiExceptionHandler/GlobalExceptionHandler, refactor de store, regla ArchUnit @Order). `./mvnw verify` OK: 95 tests unitarios + 40 IT.
- 2026-12-07 — Fase 2 implementada (spec, README, AGENTS.md, ErrorHandlingIT). `./mvnw verify` OK: 95 tests unitarios + 44 IT.
- 2026-12-07 — Ronda de correccion (review approved-with-notes): regla ArchUnit estricta, propiedades sin null y con orden, log de 5xx en handleExceptionInternal, AGENTS/README, tests 409 en store y UUID. verify OK: 102 + 44 IT.

## Recibo de revisión
- Revisión 1 (opus, riesgo medium) sobre `5f1a9435fee4a257`: approved-with-notes (6 notas: valor de `@Order` en ArchUnit, nulos/orden en propiedades extra, log de 5xx de REEH, `@ResponseStatus`, README, 2 tests).
- Corrección única aplicada (`corrections: 1`); re-revisión (sonnet) sobre `4e848a12ef2c279a`: approved. ArchUnit probado con una clase infractora temporal.
- Tests: 102 unit + 44 IT en verde (`./mvnw verify`).
