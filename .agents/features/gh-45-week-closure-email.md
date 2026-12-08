---
slug: gh-45-week-closure-email
state: closed  # draft | planned | implementing | checking | ready | closed | needs-decision
size: L
risk: medium            # sin migracion ni cambio de contrato REST; riesgo en fiabilidad/PII/dependencia del contrato de #21
plan_approved: yes
base: a67bd4010c45a633c113372d8730f2e33ab51a3a
candidate: 7193f0b2bb1b43b0 # hash del candidato congelado (candidate.sh)
tests: pass  # pending | pass | fail
review: approved-with-notes  # pending | approved | approved-with-notes | changes-requested
corrections: 1
---

# GH-45 — Email a cada empleado con su horario y saldo al cerrar la semana

## Objetivo
Tras cerrar una semana (#21), enviar un email por empleado asignado con su horario final (turnos por dia, dias libres),
horas contratadas/planificadas/diferencia y su saldo actual. El envio es posterior al commit, asincrono y su fallo
nunca afecta al cierre.

## Contexto
- Rama `feature/GH-45-week-closure-email` en el worktree `/Users/frank/Development/spb-worktrees/gh-45`. Depende de #21
  (no mergeada): se disena contra el contrato D12 de `.agents/features/gh-19-21-22-week-closure.md`:
  `week/domain/event/WeekClosedEvent(UUID closureId, UUID storeId, IsoWeek week, List<Entry(UUID assignmentId, UUID employeeId, UUID movementId /*null si diferencia 0*/)>)`
  publicado dentro de la transaccion del cierre, incluyendo empleados con diferencia 0.
- **`Employee` ya tiene email**: obligatorio, validado (`Blank`/`InvalidCharacter`/`Size`/`InvalidFormat`), `varchar(254) not null`
  y unico case-insensitive (`V3__create_employees_table.sql`, `employee/domain/Employee.java`). No hace falta campo,
  migracion ni cambio de spec; no existe el caso "empleado sin email". `Employee` tambien trae `currentBalance`.
- `GetWeekPlanUseCase.get(storeId, IsoWeek)` (`planning`) devuelve `WeekPlanEntry(assignment, employeeName, shifts, hours)`
  ordenado, con 3 consultas; no trae email ni saldo (nota del recibo #19). `ListEmployeesByIdUseCase.list(ids)` (`employee`)
  devuelve `Employee` completos (nombre, email, `currentBalance`) en lote. `GetStoreUseCase` da el nombre de tienda.
- No hay `@EnableAsync` ni dependencia de mail en `pom.xml`. `spring.threads.virtual.enabled=true`: el executor
  de `@Async` de Boot ya usa hilos virtuales. `docker-compose.yml` tiene `postgres` y `keycloak` (este ultimo con
  `127.0.0.1:` en el puerto); `spring-boot-docker-compose` levanta todos los servicios en `dev`.
- `application.yaml` multi-documento con `dev` y `test`; `app.*` para propiedades propias (`app.timezone`, `app.cors`).

## Criterios de aceptacion
- [ ] Cerrar una semana envia exactamente un email por empleado asignado (incluidos los de diferencia 0) con: tienda,
      semana ISO y fechas, turnos por dia (`HH:mm–HH:mm`, turno partido incluido) y dias libres, contratadas/planificadas/
      diferencia y saldo actual.
- [ ] Si el cierre hace rollback o responde 409 no se envia ningun email.
- [ ] Con el SMTP caido el cierre responde 201 y lo persistido es identico; el fallo se registra (solo `employeeId`, sin
      email ni nombre) tras un numero acotado de intentos.
- [ ] Sin `app.mail.enabled=true` no se abre ninguna conexion SMTP y la app arranca sin configuracion de mail.
- [ ] Tests unitarios del constructor de contenido; IT con SMTP de pruebas (GreenMail). `./mvnw verify` y `ArchitectureTest` verdes.

## Decisiones
| Decision | Elegido | Alternativa | Por que |
|---|---|---|---|
| D1 Email del empleado | Ya existe y es obligatorio: sin cambios de modelo | Campo opcional + migracion | Verificado en V3 y en `Employee`; ni migracion ni spec ni caso de "sin email" |
| D2 Contexto propietario | Contexto nuevo **`notification`** (hoja del grafo): `notification → week (solo el evento), planning, employee, store`; nadie depende de el | Dentro de `week` | `week` no debe depender de mail ni de `employee` para formatear; como hoja no hay ciclos. Futuros canales/avisos viven ahi |
| D3 Estructura | `notification/domain/EmailMessage(to, subject, text, html)` + puerto `notification/domain/EmailSender.send(EmailMessage)`; `application/service/WeeklyScheduleEmailBuilder` (Java puro, testeable); `application/listener/WeekClosedNotificationListener`; `infrastructure/adapter/out/mail/{SmtpEmailSender, NoOpEmailSender}`; `infrastructure/config/MailConfig`. El listener vive en `application` (el dominio de `week` ya lo publica; no es adaptador REST) | Puerto `WeeklyScheduleNotifier` como en la issue | Puerto generico de envio, contenido en `application` donde se testea sin SMTP; el nombre de la issue era "e.g." |
| D4 Lectura tras commit | El listener `@Async @TransactionalEventListener(AFTER_COMMIT)` llama a `GetStoreUseCase`, `GetWeekPlanUseCase` y `ListEmployeesByIdUseCase` (cada uno su propia transaccion de solo lectura), filtra por `assignmentId`/`employeeId` del evento y construye un email por empleado. Diferencia = `WeekPlanEntry.hours().difference()`; saldo = `Employee.currentBalance`. `movementId` no se usa | Meter email/saldo/turnos en el evento | Evento pequeno y estable (D12 de #21), sin cambiar `WeekPlanEntry`; reutiliza los casos de uso por lotes (sin N+1). Tras #22 la semana cerrada es inmutable, asi que el plan releido == lo consolidado |
| D5 Saldo mostrado | `currentBalance` leido tras el commit (puede incluir un ajuste manual posterior en la ventana de milisegundos); se rotula "current balance" y se muestra la diferencia de la semana como el movimiento del cierre | Saldo exacto al cierre (snapshot) | Un snapshot exigiria columna/migracion; la ventana es despreciable para un aviso informativo |
| D6 Fiabilidad | **Fire-and-forget con reintento acotado en memoria**: por empleado, 3 intentos con backoff (1 s, 4 s) usando `org.springframework.core.retry.RetryTemplate` (core de Framework 7, sin dependencia extra; si no estuviera disponible, bucle simple); un empleado que falla no impide los demas; tras agotar, `log.warn` con `employeeId`, `closureId` y causa (sin email ni nombre). Timeouts SMTP de conexion/lectura/escritura de 5 s | Tabla outbox (`week_closure_notifications` con estado/intentos + planificador) | Perder un email es de bajo impacto y la issue excluye "re-sending"; un duplicado es peor que una perdida. Outbox = migracion, scheduler, bloqueo entre instancias y limpieza: desproporcionado. Se asume: si la JVM cae entre commit y envio, el email se pierde |
| D7 Idempotencia | No hace falta tabla de deduplicacion: el cierre ocurre una sola vez (unique de `week_closures` + lock, #21) y el evento solo llega con commit; el reintento ocurre unicamente si `send` lanzo excepcion (duplicado teorico solo si el SMTP acepta y la conexion cae despues) | Clave de idempotencia en BD | Misma justificacion que D6 |
| D8 Asincronia | `@EnableAsync` en `MailConfig` y `@Async` en el listener (executor por defecto de Boot, hilos virtuales; sin `synchronized`). El listener captura `Exception` completo: jamas propaga | Executor propio con cola acotada | Un cierre envia decenas de emails como mucho; el executor de Boot basta |
| D9 Libreria de mail | `spring-boot-starter-mail` (Jakarta Mail via Angus; `JavaMailSender`). `SmtpEmailSender` con `MimeMessageHelper` multipart (texto + HTML, UTF-8) | `SimpleMailMessage` solo texto | La issue pide HTML + texto plano |
| D10 Plantillas | **Java puro** (`WeeklyScheduleEmailBuilder` con `StringBuilder` y escape HTML propio de nombre/tienda) sin Thymeleaf | Thymeleaf texto + HTML | Dos plantillas cortas; evita una dependencia y su autoconfiguracion. Si el contenido crece, migrar a Thymeleaf detras de la misma clase. Subject sin datos del usuario (`Your schedule for 2026-W49`) para evitar inyeccion de cabeceras |
| D11 Configuracion | `app.mail.enabled` (env `APP_MAIL_ENABLED`, defecto `false`), `app.mail.from` (env `APP_MAIL_FROM`, requerido si enabled), `spring.mail.*` (host, puerto, usuario y clave) desde variables de entorno. `MailConfig` con `@ConditionalOnProperty`: `enabled=true` → `SmtpEmailSender`; en otro caso `NoOpEmailSender` (log DEBUG con `employeeId`). Validar al arrancar que `from` existe si enabled. `management.health.mail.enabled=false` (el indicador de mail de Actuator pondria el readiness en DOWN con el SMTP caido) | Siempre activo | Despliegues y tests sin SMTP siguen funcionando; no se acopla la salud de la app al correo |
| D12 SMTP de dev | `mailpit` (`axllent/mailpit`) en `docker-compose.yml` con `127.0.0.1:1025:1025` (SMTP) y `127.0.0.1:8025:8025` (UI); perfil `dev`: `app.mail.enabled: true`, `spring.mail.host: localhost`, `port: 1025`, `from: shift-planner@localhost`. `test`: `enabled: false` por defecto | Sin catcher | Pedido por la issue; solo loopback como keycloak |
| D13 SMTP de test | **GreenMail** (`greenmail-junit5`, scope test, en la JVM, sin Docker), arrancado en el IT con `@RegisterExtension` y `@DynamicPropertySource` (`app.mail.enabled=true`, host/puerto). Verificar la compatibilidad de version con Jakarta Mail 2.x / Boot 4 al anadirlo; la version no la gestiona Boot, se fija en `pom.xml` | Mailpit con Testcontainers | Ligero, rapido, `*IT` sin otra imagen; Mailpit no aporta nada que GreenMail no cubra aqui |
| D14 Idioma del contenido | **PENDIENTE (producto)**. Recomendado: ingles ahora (lo dice la issue: "English for now", i18n despues) con todo el texto en `WeeklyScheduleEmailBuilder` para poder cambiarlo; fechas ISO (`Mon 2026-12-07`), horas `HH:mm`, horas con 2 decimales y signo explicito en diferencia/saldo | Espanol | Los destinatarios estaran en Espana (zona `Europe/Madrid`); es decision de producto, no tecnica |
| D15 Contenido del email | Saludo con nombre; tienda; `Week 49 of 2026 (2026-11-30 to 2026-12-06)`; tabla de 7 dias lun–dom con turnos (`09:00–13:00, 17:00–21:00`) o `Day off`; `Contracted`, `Planned`, `Difference` (positivo = la empresa te debe horas, mismo signo que #21), `Current balance`. Con diferencia 0, texto sin linea de movimiento | Solo resumen sin tabla | Es el alcance de la issue |
| D16 Orden de PRs | Implementar sobre #21 mergeada; recomendado esperar tambien a #22 (inmutabilidad de la semana cerrada, D4). Si #22 no esta, el email puede reflejar una edicion posterior al cierre (ventana minima, aceptada) | Incluir los datos en el evento | Coherente con D4 |

## Plan

### Fase 1 — Email al cerrar la semana (una sola fase vertical)
- Riesgo: medium (dependencia nueva, PII, contrato del evento de #21 aun no mergeado; sin migracion ni cambio de API REST)
- Ficheros previstos (bajo `src/main/java/com/frcalderon/shiftplanner/`):
  - `pom.xml`: `spring-boot-starter-mail`; test `greenmail-junit5`
  - `docker-compose.yml`: servicio `mailpit` (127.0.0.1)
  - `src/main/resources/application.yaml`: `app.mail.*`, `spring.mail.*` desde env, timeouts, `management.health.mail.enabled=false`, overrides `dev`/`test`
  - `notification/domain/{EmailMessage, EmailSender}.java`
  - `notification/application/service/WeeklyScheduleEmailBuilder.java`
  - `notification/application/listener/WeekClosedNotificationListener.java` (D4, D6, D8)
  - `notification/infrastructure/adapter/out/mail/{SmtpEmailSender, NoOpEmailSender}.java`
  - `notification/infrastructure/config/{MailConfig, MailProperties}.java`
  - `AGENTS.md`: contexto `notification`, Mailpit (UI `http://localhost:8025`), variables `APP_MAIL_*`, politica de fiabilidad
- Tests que la demuestran:
  - `WeeklyScheduleEmailBuilderTest`: turno partido, dia libre, diferencia positiva/negativa/cero y signo, escape HTML de nombre/tienda, fechas ISO de la semana (W53, cambio de anio), texto y HTML coherentes, subject sin datos personales
  - `WeekClosedNotificationListenerTest` (Mockito): un `EmailMessage` por empleado del evento (incluida diferencia 0), ignora asignaciones fuera del evento, reintenta 3 veces y continua con el siguiente si uno falla, nunca propaga, el log no contiene email/nombre
  - `MailConfigTest` (ApplicationContextRunner): `enabled=false` → `NoOpEmailSender` sin `JavaMailSender`; `enabled=true` sin `from` → falla el arranque
  - `ArchitectureTest` existente: sin ciclos (nadie depende de `notification`)
  - `WeekClosureEmailIT` (`@IntegrationTest` + GreenMail + awaitility): cierre de semana de 3 empleados (uno con turno partido) → exactamente 3 mensajes con destinatarios y contenido esperados; segundo cierre (409) → ningun mensaje adicional; cierre con fallo forzado a mitad (`@MockitoSpyBean WeekClosureRepository`, como `WeekClosureRollbackIT`) → 0 mensajes; GreenMail parado → cierre 201, movimientos/saldos/clausura persistidos y fallo registrado
- [x] Dependencias, propiedades y `docker-compose` (Mailpit)
- [x] Dominio, builder y puerto
- [x] Listener asincrono con reintento acotado y aislamiento por empleado
- [x] Adaptadores SMTP/no-op y `MailConfig`
- [x] Tests unitarios e IT
- [x] `AGENTS.md`
- [x] `./mvnw verify` verde. Hecho cuando: criterios verificados; PR con `Closes #45`

## Riesgos transversales
- **Dependencia del contrato de #21** (medium): `WeekClosedEvent` aun no existe; si cambia la forma de `Entry`, el listener
  se ajusta (cambio local). Rebasar sobre #21 antes de implementar.
- **Fiabilidad** (medium): email perdido si la JVM cae tras el commit o si el SMTP falla las 3 veces; documentado y
  aceptado (D6). Sin reenvio manual (fuera de alcance).
- **PII/seguridad** (medium): no loguear email ni nombre; subject sin datos de usuario; HTML con escape; las claves SMTP
  solo por variables de entorno; Mailpit solo en loopback; en prod exigir STARTTLS
  (`spring.mail.properties.mail.smtp.starttls.enable`) y documentarlo.
- **Rendimiento/concurrencia** (low): decenas de emails por cierre, hilos virtuales con timeouts de 5 s; el listener no
  retiene la transaccion del cierre. Sin transaccion activa en el hilo `@Async`, las lecturas usan sus casos de uso (D4).
- **Salud** (low): sin desactivar el indicador de mail, un SMTP caido pondria `/actuator/health` en DOWN (D11).
- **Tests asincronos** (low): awaitility, no `Thread.sleep`; el "ninguno" se comprueba tras esperar la ventana del
  listener (p. ej. un listener de test que cuenta ejecuciones del evento).
- **Sin migracion de BD, sin cambio de API REST, compatibilidad hacia atras total** (feature aditiva y desactivada por defecto).

## Preguntas de producto
- D14: idioma de los emails. Recomendado: ingles ahora, como pide la issue, con el texto aislado para i18n posterior.
  Si prefieres espanol, solo cambia el builder.
- Supuestos por defecto (revertibles): se envia tambien a empleados con diferencia 0; envio solo si `app.mail.enabled=true`
  (desactivado por defecto); sin reenvio manual.

## Recibo de revisión
<pendiente>

## Registro
- 2026-12-07 — creado y planificado (1 fase) sobre `develop` `ba48222`, diseñado contra el contrato D12 de #21. `plan_approved: no`.

- 2026-12-07 — fase 1 implementada sobre `develop` `a67bd40` (#21 y #22 mergeadas); `./mvnw clean verify` verde (757 tests, 0 fallos). Sin commit.
- 2026-12-07 — correccion 1 (review): fechas en espanol (es-ES), fallo claro sin `spring.mail.host`, notas de fiabilidad en AGENTS.md.

## Decisiones del usuario (2026-12-07)
- Emails en **español** (texto aislado en el builder para poder traducirlo después). Los mensajes de error de la API siguen en inglés.
- Se envía a **todos** los empleados de la semana cerrada, también con diferencia 0.
- Plan aprobado por el orquestador. Implementación tras mergear #21 (contrato `WeekClosedEvent`) y, preferiblemente, #22.

## Recibo de revisión
- Candidato `8298e6c565483d4a` (base `a67bd40`), revisión sonnet riesgo medium: approved-with-notes, sin bloqueantes. Verificado: AFTER_COMMIT + @Async (lecturas en transacciones nuevas, nada en rollback/409, `@EnableAsync` sin efectos laterales), aislamiento por empleado, sin PII en logs ni subject, HTML escapado, saldo leído tras el commit, arranque sin SMTP.
- Corrección única: fechas en español con locale `es-ES` fijo; arranque falla con mensaje claro si `app.mail.enabled=true` sin `spring.mail.host`; límites documentados (SMTP caído ≈ 3 × timeouts por empleado; correos en vuelo perdidos al apagar). Candidato final `7193f0b2bb1b43b0`.
- Tests: 758 (unit + IT, incl. `WeekClosureEmailIT` con GreenMail).

- 2026-12-08 — Cerrado: todas las issues del documento mergeadas en develop.
