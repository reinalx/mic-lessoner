## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#4)

- [x] 1.1 Añadir a `v1/components/errors/components.yml` el campo opcional `details` de `Problem` y documentar en la
  respuesta `Unauthorized` los códigos `UNAUTHENTICATED` y `SESSION_EXPIRED`. Verificar que
  `./mvnw -pl api-rest -am generate-sources` sigue generando sin errores.
- [x] 1.2 Crear `v1/components/auth/components.yml` con `LoginRequest` y `LoginLockedProblem`, y
  `v1/services/auth/{login,logout,me}.yml` con las operaciones, respuestas (`204` sin cuerpo en las tres) y
  `security` de design.md §1. Registrar el tag `auth`, los paths y los `securitySchemes` en `openapi-rest.yml`.
  Verificar que se genera `AuthApi` con `logIn`, `logOut` y `checkSession`, que ninguna respuesta tiene el nombre del
  usuario y que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio

- [x] 2.1 `OwnerId` y `Username` (normalización, vacío y más de 100 caracteres), con su `DomainGenerator` para
  Instancio. Verificar con tests unitarios de cada invariante.
- [x] 2.2 Agregado `LoginAttempts` con el límite de 5 y el bloqueo de 15 minutos. Verificar con tests: bloqueo al
  quinto fallo, `retryAfter` redondeado hacia arriba, sin alargarlo durante el bloqueo, reinicio tras un acierto y
  serie nueva al vencer el bloqueo.
- [x] 2.3 `PasswordFingerprint` (SHA-256 en hexadecimal del hash). Verificar con tests: mismo hash, misma huella;
  hashes distintos, huellas distintas; 64 caracteres hexadecimales.
- [x] 2.4 Añadir `INVALID_CREDENTIALS`, `LOGIN_LOCKED`, `UNAUTHENTICATED`, `SESSION_EXPIRED` y `ACCESS_DENIED` a
  `ErrorCode`. Verificar con `ErrorCodeTest` actualizado.

## 3. Casos de uso (`application`)

- [x] 3.1 Puertos de salida `ports/output/auth` (`LoginAttemptsRepository`, `CredentialsVerifier`, `AuthSession`,
  `PasswordFingerprintRepository` y `SessionStore`) y `ports/output/owner/CurrentOwner`. Verificar que el módulo
  compila sin dependencias web.
- [x] 3.2 `LogInCommand`, `LogInUseCase` y `LogInHandler` según design.md §6 (`noRollbackFor`, `Clock`). Verificar con
  tests MockK + Instancio: bloqueado sin llamar a `CredentialsVerifier`, fallo que guarda y lanza
  `INVALID_CREDENTIALS`, quinto fallo que lanza `LOGIN_LOCKED` con `retryAfterSeconds`, y acierto que reinicia y llama
  a `AuthSession.start` con el `OwnerId`.
- [x] 3.3 `LogOutCommand`, `LogOutUseCase` y `LogOutHandler`. Verificar con un test que delega en `AuthSession.end`.
- [x] 3.4 `ApplyPasswordRotationCommand`, `ApplyPasswordRotationUseCase` y `ApplyPasswordRotationHandler` (design.md
  §3). Verificar con tests: sin huella guardada o con otra huella, cierra todas las sesiones y guarda la nueva; con la
  misma huella, no cierra nada ni guarda.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 Migraciones `V<AAAAMMDDHHmm>__create_login_attempt.sql`, `V<AAAAMMDDHHmm>__create_password_fingerprint.sql`
  y `V<AAAAMMDDHHmm>__create_spring_session.sql` (la última copia `schema-postgresql.sql` de Spring Session). Verificar
  con `DatabaseMigrationIT` (sin migraciones pendientes) y con Hibernate en `validate`.
- [x] 4.2 `LoginAttemptsDb`, mapper MapStruct, repositorio Spring Data y adaptador de `LoginAttemptsRepository`, con
  `lockFor` (`INSERT … ON CONFLICT DO NOTHING` + `PESSIMISTIC_WRITE`). Verificar con un test de Testcontainers que
  crea la fila la primera vez y guarda contador y bloqueo.
- [x] 4.3 `PasswordFingerprintDb`, mapper MapStruct, repositorio Spring Data y adaptador de
  `PasswordFingerprintRepository`. Verificar con un test de Testcontainers que guarda, lee y reemplaza la huella de un
  propietario.

## 5. API REST (`api-rest`)

- [x] 5.1 `AuthController` implementa `AuthApi`: `logIn` y `logOut` sobre sus casos de uso, con el mapper REST de
  `LoginRequest`, y `checkSession` que responde `204` (design.md §5). Verificar con tests de controlador: `204` en las
  tres, `400` por validación y que `LOGIN_LOCKED` sale como `429` con `details.retryAfterSeconds`.

## 6. Seguridad y sesión (`boot`)

- [x] 6.1 `AuthProperties` validadas (`username`, hash bcrypt y `owner-id` UUID), bean `Clock`, `BCryptPasswordEncoder`
  y exclusión de `UserDetailsServiceAutoConfiguration`. Verificar con un test de que el contexto no arranca si falta o
  no es válida alguna propiedad.
- [x] 6.2 Adaptadores `CredentialsVerifier` (sin diferencias de tiempo, usuario normalizado y contraseña de más de 72
  bytes como incorrecta), `AuthSession` (el cierre expira siempre la cookie `SESSION`), `SessionStore` y
  `CurrentOwner` (`UNAUTHENTICATED` sin sesión), con `OwnerPrincipal` serializable que implementa `Principal`.
  Verificar con tests unitarios.
- [x] 6.3 `spring-session-jdbc`, configuración de sesión y cookie en `application.yml` (design.md §7) y
  `SessionCookieRenewalFilter`. Verificar en el IT de 7.1 la cookie `SESSION` (`HttpOnly`, `Secure`,
  `SameSite=Lax`, `Max-Age` de 30 días) y su renovación.
- [x] 6.4 Reescribir `SecurityConfig` (reglas, punto de entrada con `UNAUTHENTICATED` o `SESSION_EXPIRED` y cookie
  expirada, Problem Details en `401`/`403`, CSRF para SPA, `requestCache` nulo y sin `@Profile`) y eliminar
  `ItSecurityConfig`. Verificar con los IT de 7.1.
- [x] 6.5 `PasswordRotationCheck` (`SmartInitializingSingleton`) que llama a `ApplyPasswordRotationUseCase` con el
  `owner-id` y la huella del hash configurado. Verificar en el IT de 7.2.

## 7. Tests de integración (`boot`)

- [x] 7.1 `AuthIT` (`@IntegrationTest`, con las propiedades de un usuario de prueba y vaciando `login_attempt` y
  `spring_session` antes de cada test). Verificar cada escenario de `specs/auth/spec.md` salvo la rotación: acceso
  (`204` sin cuerpo), mensaje genérico, bloqueo y desbloqueo (moviendo `locked_until` en BD), intentos concurrentes,
  sesión vencida (moviendo `last_access_time` 31 días atrás) con `SESSION_EXPIRED` y cookie expirada, cierre de sesión
  con dos sesiones abiertas, `/me` con y sin sesión, `401` en `/api/**` y `403` sin CSRF.
- [x] 7.2 `PasswordRotationIT`: con dos sesiones abiertas, cambiar la huella guardada en BD y ejecutar
  `PasswordRotationCheck`: las dos responden `401 SESSION_EXPIRED`. Sin cambiarla, siguen dentro. Restaurar la huella
  del hash de prueba al terminar.
- [x] 7.3 Actualizar `ApplicationIT`: `/api/entries` sin sesión responde `401 UNAUTHENTICATED` en Problem Details.
  Verificar con `./mvnw verify`.

## 8. Documentación y cierre

- [ ] 8.1 README: variables `LESSONER_AUTH_*` y `LESSONER_SECURE_COOKIES`, cómo generar el hash bcrypt y el UUID,
  cómo escapar `$` y cómo rotar la contraseña (cambiar el hash y reiniciar cierra todas las sesiones). Verificar
  arrancando en local con esas instrucciones, haciendo login con `curl` y rotando el hash.
- [ ] 8.2 `./mvnw verify` en verde (Spotless, ktlint y JaCoCo) y checklist de definición de hecho de
  reinalx/mic-lessoner#11 actualizado. «Los datos se filtran siempre por el propietario autenticado» queda cubierto
  por `CurrentOwner`, porque aún no hay agregados con datos.
