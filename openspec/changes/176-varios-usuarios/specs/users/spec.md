## Purpose

Permitir que varias personas usen la misma instalación de Lessoner, cada una con su acceso y sus propios registros, y que
quien la administra gestione los usuarios desde la línea de comandos.

## ADDED Requirements

### Requirement: Crear un usuario
El comando `users add <usuario>` SHALL crear un usuario activo con un identificador de propietario nuevo y la contraseña
recibida. El nombre se guarda sin espacios alrededor y en minúsculas, y SHALL tener entre 1 y 100 caracteres. El usuario SHALL
poder entrar de inmediato, sin reiniciar la aplicación, con su catálogo inicial de etiquetas y ningún otro registro. Si el
nombre ya existe, aunque el usuario esté desactivado, SHALL rechazarlo sin cambiar nada.

#### Scenario: Usuario nuevo
- **WHEN** con la aplicación en marcha se ejecuta `users add Ana` con una contraseña válida
- **THEN** el comando termina con código `0`
- **AND** `POST /api/auth/login` con `ana` y esa contraseña responde `204`
- **AND** `GET /api/tags` devuelve las 12 etiquetas del catálogo y no hay entradas ni clases

#### Scenario: Nombre en uso
- **WHEN** existe `ana` y se ejecuta `users add ANA`
- **THEN** el comando termina con código `1` e indica que el nombre ya existe
- **AND** la contraseña y los registros de `ana` no cambian

### Requirement: Contraseñas
Toda contraseña nueva SHALL tener al menos 8 caracteres y como mucho 72 bytes en UTF-8. Los comandos SHALL pedirla por la
entrada estándar: en una terminal, dos veces y sin mostrarla; sin terminal, leyendo una línea. MUST NOT aceptarla como
argumento. El sistema SHALL guardar solo su hash bcrypt, y ni la contraseña ni el hash MUST aparecer en la salida o en los
logs.

#### Scenario: Contraseña corta
- **WHEN** se ejecuta `users add ana` con una contraseña de 7 caracteres
- **THEN** el comando termina con código `1`, indica el mínimo y no crea el usuario

#### Scenario: Las dos contraseñas no coinciden
- **WHEN** en una terminal se escriben dos contraseñas distintas
- **THEN** el comando termina con código `1` y no cambia nada

#### Scenario: Contraseña desde un script
- **WHEN** se ejecuta `users add ana` sin terminal y con la contraseña en la primera línea de la entrada estándar
- **THEN** se crea el usuario con esa contraseña

### Requirement: Cambiar la contraseña
El comando `users set-password <usuario>` SHALL sustituir la contraseña, cerrar todas las sesiones de ese usuario y anular su
bloqueo por intentos fallidos. MUST NOT afectar a las sesiones de los demás.

#### Scenario: Contraseña nueva
- **WHEN** `ana` y `luis` tienen sesiones abiertas y se cambia la contraseña de `ana`
- **THEN** las peticiones con las sesiones de `ana` responden `401` con `code` `SESSION_EXPIRED` y las de `luis` se atienden
- **AND** `ana` entra con la contraseña nueva, y con la anterior recibe `401` con `code` `INVALID_CREDENTIALS`

#### Scenario: Usuario bloqueado
- **WHEN** `ana` está bloqueada por intentos fallidos y se cambia su contraseña
- **THEN** puede entrar con la nueva sin esperar

### Requirement: Desactivar y reactivar
El comando `users deactivate <usuario>` SHALL impedir que el usuario entre y cerrar todas sus sesiones, conservando sus
registros. `users reactivate <usuario>` SHALL permitirle entrar de nuevo con la misma contraseña y anular su bloqueo por
intentos fallidos. Repetir cualquiera de los dos MUST NOT dar error.

#### Scenario: Desactivar
- **WHEN** `ana` tiene una sesión abierta y se ejecuta `users deactivate ana`
- **THEN** su siguiente petición responde `401` con `code` `SESSION_EXPIRED`
- **AND** no puede volver a entrar

#### Scenario: Reactivar
- **WHEN** después se ejecuta `users reactivate ana`
- **THEN** `ana` entra con su contraseña de siempre y ve todos sus registros

### Requirement: Listar los usuarios
El comando `users list` SHALL mostrar en la salida estándar el nombre, el estado y la fecha de alta de cada usuario, ordenados
por nombre, y MUST NOT mostrar contraseñas ni hashes.

#### Scenario: Lista con un usuario desactivado
- **WHEN** existen `luis`, activo, y `ana`, desactivada, y se ejecuta `users list`
- **THEN** aparecen `ana` como desactivada y después `luis` como activo, con su fecha de alta

### Requirement: Resultado de los comandos
Los comandos SHALL terminar con código `0` si se han completado, `1` si no se han podido completar y `2` si la acción no existe
o faltan o sobran argumentos. Los errores SHALL explicarse en español en la salida de error. Una vez terminado, el proceso
MUST NOT quedarse en marcha.

#### Scenario: Usuario inexistente
- **WHEN** se ejecuta `users deactivate nadie`
- **THEN** el comando termina con código `1` e indica que ese usuario no existe

#### Scenario: Uso incorrecto
- **WHEN** se ejecuta `users` sin acción o `users add` sin nombre
- **THEN** el comando termina con código `2` y muestra cómo se usa

### Requirement: Datos separados por usuario
Cada usuario SHALL ver y modificar únicamente sus entradas, clases, etiquetas, métricas y repasos. Un recurso de otro usuario
SHALL responder igual que uno que no existe. Las reglas de «solo uno» (la clase activa, el repaso en curso y los nombres de
etiqueta) SHALL aplicarse por usuario.

#### Scenario: Recurso de otro usuario
- **WHEN** `luis` pide, edita o elimina por su identificador una entrada, una clase, una etiqueta o un repaso de `ana`
- **THEN** la respuesta es la misma que con un identificador inexistente
- **AND** el recurso de `ana` no cambia

#### Scenario: Listados y métricas
- **WHEN** `ana` tiene registros y `luis` no, y `luis` consulta sus listados y sus métricas
- **THEN** están vacíos o a cero, salvo su catálogo de etiquetas

#### Scenario: Una clase activa cada uno
- **WHEN** `ana` tiene una clase activa y `luis` inicia otra
- **THEN** la de `luis` se crea y la de `ana` sigue activa

### Requirement: Importar el usuario único anterior
Si no hay usuarios y están definidas las tres variables `LESSONER_AUTH_*`, el sistema SHALL crear un usuario con ese nombre,
ese hash y ese identificador de propietario antes de atender peticiones o ejecutar un comando. Sus registros y sus sesiones
SHALL conservarse. Si faltan algunas o no son válidas, SHALL negarse a arrancar e indicar cuáles. Si ya hay usuarios, SHALL
ignorarlas. Una variable vacía cuenta como no definida.

#### Scenario: Actualizar una instalación
- **WHEN** una instalación con registros y una sesión abierta arranca con la versión nueva y las mismas variables
- **THEN** la sesión sigue atendiendo peticiones y están todos los registros
- **AND** se puede entrar con las credenciales de siempre y las etiquetas no se han duplicado

#### Scenario: Variables que ya no se usan
- **WHEN** ya hay usuarios y la aplicación arranca con otro `LESSONER_AUTH_PASSWORD_HASH`
- **THEN** ninguna contraseña cambia y el log avisa de que esas variables ya no se usan

#### Scenario: Configuración incompleta
- **WHEN** no hay usuarios y la aplicación arranca solo con `LESSONER_AUTH_USERNAME`
- **THEN** no arranca y el error indica las variables que faltan

### Requirement: Instalación sin usuarios
Sin usuarios, sin variables `LESSONER_AUTH_*` y sin registros anteriores, la aplicación SHALL arrancar y avisar en el log de
que hay que crear un usuario. Si hay registros anteriores, SHALL negarse a arrancar y a ejecutar comandos, e indicar que hay
que definir esas variables una vez para no perder el acceso a ellos.

#### Scenario: Instalación nueva
- **WHEN** la aplicación arranca con una base de datos vacía y sin las variables
- **THEN** `/actuator/health` responde `200` y cualquier acceso responde `401` con `code` `INVALID_CREDENTIALS`

#### Scenario: Registros sin usuario
- **WHEN** hay registros de la versión anterior, no hay usuarios ni variables y se ejecuta `users add ana`
- **THEN** el comando termina con código `1`, explica cómo recuperar los registros y no crea el usuario
