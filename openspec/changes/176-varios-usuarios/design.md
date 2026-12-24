## Context

- `ConfiguredCredentialsVerifier` compara con `AuthProperties` (tres variables obligatorias). `PasswordRotationCheck`
  compara al arrancar la huella del hash con `password_fingerprint` y, si cambia, `SessionStore.closeAll()` cierra las
  sesiones de todos.
- `InitialTagCatalogRunner` crea el catálogo de etiquetas al arrancar, solo para `AuthProperties.ownerId`.
- Todas las consultas de `lessoner-postgresql` sobre datos del usuario reciben el `ownerId`, y casi todos los recursos
  tienen ya tests con datos de otro propietario insertados por SQL. `CurrentOwner` lo saca de la sesión.
- `OwnerPrincipal.getName()` es el `ownerId`, y Spring Session guarda ese nombre en `spring_session.principal_name`, que
  tiene índice.
- `LogInHandler` bloquea la fila de `login_attempt` del usuario durante todo el acceso.

## Goals / Non-Goals

**Goals:**
- Que las reglas de usuarios y contraseñas vivan en `domain` y `application`, para que una pantalla futura las reutilice.
- Que actualizar una instalación existente no pueda dejar sus registros sin dueño.

**Non-Goals:**
- Cambiar `CurrentOwner`, `AuthSession` o cualquier consulta de datos.
- Proteger los datos de quien administra la máquina: tiene acceso a la base de datos.

## Decisions

### 1. Modelo

`domain/user`:
- `User(ownerId, username, passwordHash, active)`, con `changePassword(hash)`, `deactivate()` y `reactivate()`. Reutiliza
  `OwnerId` como identificador: es el que ya llevan los datos, y otro id obligaría a relacionarlos.
- `PasswordHash`: valida el formato bcrypt con la expresión que hoy está en `AuthProperties`. Su `toString` no lo muestra.
- `NewPassword`: al menos 8 caracteres y como mucho 72 bytes en UTF-8, el límite de bcrypt. Su `toString` tampoco la muestra.
- `Username` no cambia: sin espacios alrededor, en minúsculas y hasta 100 caracteres.
- `ErrorCode`: `USER_NOT_FOUND` (404), `USERNAME_IN_USE` (409) e `INVALID_NEW_PASSWORD` (400).

Tabla `app_user`: `owner_id uuid primary key`, `username varchar(100) not null unique`, `password_hash varchar(60) not
null`, `active boolean not null`, `created_at` y `updated_at timestamptz not null`. Se llama `app_user` porque `user` es
palabra reservada en PostgreSQL.

### 2. Casos de uso y puertos (`application`)

| Caso | Qué hace, en una transacción |
|---|---|
| `commands/createuser` | Crea el usuario con un `OwnerId` nuevo y su catálogo de etiquetas (`SeedInitialTagCatalogUseCase`). |
| `commands/changepassword` | Guarda el hash, borra los intentos fallidos y cierra las sesiones del usuario. |
| `commands/deactivateuser` | Lo desactiva y cierra sus sesiones. Repetirlo no falla. |
| `commands/reactivateuser` | Lo activa y borra sus intentos fallidos. Repetirlo no falla. |
| `commands/importconfigureduser` | Ver §5. |
| `queries/listusers` | Nombre, si está activo y fecha de alta, por nombre. Nunca el hash. |

Puertos en `ports/output/user`: `UserRepository` (`find(username)`, `findAll()`, `add(user)`, `save(user)`, `isEmpty()`) y
`PasswordHasher` (`hash(NewPassword)`), que `boot` implementa con el `PasswordEncoder` que ya existe. `SessionStore` cambia
`closeAll()` por `closeAllOf(ownerId)`, que borra por `principal_name`.

`add` se apoya en la restricción única de `username`: dos altas simultáneas con el mismo nombre dejan una y la otra recibe
`USERNAME_IN_USE`.

`changepassword`, `deactivateuser` y `reactivateuser` empiezan por `LoginAttemptsRepository.lockFor(username)`, el mismo
bloqueo que usa el acceso, para no cruzarse con uno en curso. Al crear un usuario también se borran los intentos que hubiera
con ese nombre: el contador admite nombres que no existen.

### 3. Comprobar las credenciales

`StoredCredentialsVerifier` sustituye a `ConfiguredCredentialsVerifier` tras el mismo puerto, `CredentialsVerifier`. Busca al
usuario y ejecuta **siempre** una comprobación bcrypt: contra su hash o, si no existe o está desactivado, contra uno
ficticio que se genera al arrancar con el mismo coste. Así la respuesta no distingue un usuario inexistente, uno
desactivado y una contraseña incorrecta, ni por su contenido ni por el tiempo.

### 4. Comandos en la misma aplicación

`java -jar <jar> users <acción> [usuario]`. `main` mira el primer argumento: si es `users`, arranca Spring con
`WebApplicationType.NONE` y `lazy-initialization`, ejecuta la acción y termina con su código de salida; si no, arranca el
servidor como hasta ahora.

- La carga diferida es necesaria: sin servidor web faltan los beans de sesión que piden `SecurityConfig` y
  `SpringSecurityAuthSession`, y así no se llegan a crear. Comprobado con el jar actual y un PostgreSQL vacío: sin ella el
  arranque falla (`CookieSerializer`); con ella, el catálogo de etiquetas y la rotación se ejecutan y el proceso termina
  bien en unos 6 segundos.
- `boot/users/UsersCommandLine` interpreta los argumentos, pide la contraseña y escribe el resultado en español. No tiene
  reglas: llama a los casos de uso.
- Con terminal, la contraseña se pide dos veces y no se ve. Sin terminal, se lee una línea de la entrada estándar, para que
  el instalador pueda pasarla. Nunca es un argumento, porque quedaría en el historial y en la lista de procesos.
- Códigos de salida: `0`, hecho; `1`, no se ha podido (con el motivo en la salida de error); `2`, uso incorrecto.
- El log se limita a `WARN` y va a la salida de error, sin *banner*, para que `users list` se pueda leer desde un script.
- Funciona con el servidor en marcha: los cambios se aplican sin reiniciar, porque el acceso y las sesiones se leen de la
  base de datos.

Alternativas descartadas:
- Endpoint de administración: exige roles, y crear el primer usuario seguiría necesitando otra vía.
- Script SQL en el instalador: duplica las reglas y deja fuera el catálogo de etiquetas.
- Módulo o imagen aparte: otro artefacto que publicar y mantener a la par.

### 5. Importar el usuario único

`ConfiguredUserImport` sustituye a `PasswordRotationCheck` y a `InitialTagCatalogRunner`. Se ejecuta antes de atender
peticiones y también antes de cualquier comando `users`; en modo comando la carga diferida no lo lanzaría, así que
`UsersCommandLine` lo llama primero.

| ¿Hay usuarios? | `LESSONER_AUTH_*` | ¿Hay registros anteriores? | Resultado |
|---|---|---|---|
| Sí | cualquiera | — | No se importa. Si están definidas, avisa en el log de que ya no se usan. |
| No | completas y válidas | — | Crea el usuario con ese `ownerId` y ese hash. |
| No | incompletas o no válidas | — | No arranca, e indica cuál falla. |
| No | ninguna | No | Arranca y avisa de que hay que crear un usuario. |
| No | ninguna | Sí | No arranca: pide definirlas una vez para recuperar los registros. |

La última fila evita la pérdida más probable: actualizar sin las variables, crear un usuario nuevo y encontrarse la app
vacía, con los registros en la base de datos pero sin dueño. Se detecta con `tag_catalog_seed`, que tiene una fila por cada
propietario que ha existido.

Una variable vacía cuenta como no definida, porque Docker Compose pasa así las que faltan. Por eso la validación pasa de
Bean Validation al importador. Las sesiones no se tocan: el `ownerId` y el hash son los mismos.

Alternativa descartada: importar en una migración de Flyway. No ve la configuración y quedaría atada a un único momento.

### 6. Tests

`TestAuth` y `@IntegrationTest` siguen igual: el usuario de los tests entra por la importación, que así se prueba en cada IT.
`UsersIsolationIT` crea un segundo usuario con el caso de uso, entra con los dos por la API y recorre cada recurso. Completa
los tests actuales, que insertan los datos ajenos por SQL.

## Risks / Trade-offs

- [Un acceso que termina justo mientras se cambia la contraseña o se desactiva al usuario puede guardar su sesión después
  del cierre] → La ventana es de milisegundos y repetir el comando la cierra. Comprobar el usuario en cada petición lo
  evitaría a cambio de una consulta más en todas.
- [Un hash importado con un coste de bcrypt distinto al de la aplicación tarda distinto que el ficticio y podría delatar que
  el usuario existe] → `make env` y el README usan el mismo coste, 10. Se corrige con `users set-password`.
- [Quien cambie `LESSONER_AUTH_PASSWORD_HASH` como hasta ahora no verá ningún efecto] → Aviso en el log al arrancar y
  README actualizado.
- [Quien administra pone la contraseña inicial y la conoce] → Aceptado en la issue; cambiarla desde la app será una historia
  aparte.
- [El comando arranca una segunda JVM junto al servidor] → Son unos segundos y solo al gestionar usuarios.

## Migration Plan

1. Copia de seguridad de la base de datos.
2. Desplegar con las variables `LESSONER_AUTH_*` de siempre y sin cambiar la contraseña a la vez: al desaparecer la huella,
   ese cambio no cerraría las sesiones.
3. Comprobar que se entra y que están los registros. Después se pueden quitar las variables.

Volver atrás: restaurar la copia. La versión anterior no arranca sin `password_fingerprint`.
