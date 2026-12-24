## 1. Dominio

- [ ] 1.1 `PasswordHash` y `NewPassword` (design.md §1), con su `DomainGenerator`. Verificar con tests unitarios: formato
  bcrypt, 7 y 8 caracteres, 72 y 73 bytes con caracteres de varios bytes, y `toString` sin el valor.
- [ ] 1.2 `User` con sus cambios de estado. Verificar con tests: cambiar la contraseña conserva propietario y nombre, y
  desactivar o reactivar dos veces deja el mismo estado.
- [ ] 1.3 `USER_NOT_FOUND`, `USERNAME_IN_USE` e `INVALID_NEW_PASSWORD` en `ErrorCode`. Verificar con `ErrorCodeTest`.

## 2. Persistencia

- [ ] 2.1 Migración que crea `app_user` y elimina `password_fingerprint`. Verificar con `DatabaseMigrationIT`.
- [ ] 2.2 `UserDb`, mapper MapStruct, repositorio y adaptador de `UserRepository`. Verificar con `UserRepositoryIT`: alta,
  lectura, orden de `findAll` y dos altas simultáneas con el mismo nombre, de las que solo una se guarda.
- [ ] 2.3 Consulta que dice si ha habido algún propietario (`tag_catalog_seed`). Verificar con un IT con y sin filas.

## 3. Casos de uso

- [ ] 3.1 `createuser`: propietario nuevo, catálogo de etiquetas e intentos a cero, todo o nada. Verificar con tests MockK +
  Instancio, incluidos nombre en uso y contraseña no válida.
- [ ] 3.2 `changepassword`, `deactivateuser` y `reactivateuser`, con `SessionStore.closeAllOf(ownerId)` en lugar de
  `closeAll()`. Verificar con tests: usuario inexistente, repetición sin error y orden del bloqueo.
- [ ] 3.3 `listusers`. Verificar con tests que el resultado no incluye el hash.
- [ ] 3.4 `importconfigureduser` con las cinco filas de la tabla de design.md §5. Verificar con un test por fila.

## 4. Acceso (`boot`)

- [ ] 4.1 `StoredCredentialsVerifier` en lugar de `ConfiguredCredentialsVerifier`. Verificar con tests: correcto, contraseña
  incorrecta, inexistente y desactivado, y que en los cuatro casos se ejecuta una comprobación bcrypt.
- [ ] 4.2 `JdbcSessionStore.closeAllOf` y `PasswordHasher`. Verificar con `JdbcSessionStoreTest` y con un IT en el que el otro
  usuario conserva su sesión.
- [ ] 4.3 `ConfiguredUserImport` y variables opcionales en `AuthProperties`. Eliminar `PasswordRotationCheck`,
  `ApplyPasswordRotation*`, `PasswordFingerprint*` e `InitialTagCatalogRunner` con sus tests. Verificar que no quedan
  referencias y que `AuthIT` y `TagsIT` pasan.

## 5. Comandos

- [ ] 5.1 Modo comando en `main` y `UsersCommandLine` (design.md §4). Verificar con tests: cada acción, uso incorrecto con
  código 2, error con código 1 y contraseñas que no coinciden.
- [ ] 5.2 Probar el jar construido contra un PostgreSQL real con el servidor en marcha: crear un usuario pasando la contraseña
  por la entrada estándar, entrar con él por la API sin reiniciar y desactivarlo. Verificar que la contraseña no aparece en la
  salida ni en el log, y que `users list` solo escribe la lista en la salida estándar.

## 6. Integración

- [ ] 6.1 `UsersIT` con los escenarios de `specs/users`, menos el aislamiento. Verificar que pasa.
- [ ] 6.2 `UsersIsolationIT`: dos usuarios por la API; el segundo no ve ni modifica entradas, clases, etiquetas, métricas ni
  repasos del primero, y los dos pueden tener a la vez una clase activa, un repaso en curso y etiquetas con el mismo nombre.
  Verificar que pasa.
- [ ] 6.3 IT de actualización: base de datos con la versión anterior del esquema, registros y una sesión abierta. Verificar que
  tras migrar e importar se conservan los registros, las etiquetas no se duplican y la sesión sigue valiendo.

## 7. Documentación y cierre

- [ ] 7.1 README: usuarios, comandos, actualización desde el usuario único y variables que ya no hacen falta. Actualizar
  también el *Purpose* de `openspec/specs/auth/spec.md` («único usuario configurado» y «rotación de la contraseña») y la
  frase «Un único usuario en el MVP» de `openspec/config.yaml`. Verificar siguiendo el README desde una base de datos vacía.
- [ ] 7.2 `./mvnw verify` en verde y definición de hecho de la issue marcada.
