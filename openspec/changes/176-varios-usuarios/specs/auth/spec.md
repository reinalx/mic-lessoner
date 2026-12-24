## MODIFIED Requirements

### Requirement: Acceso con credenciales
El sistema SHALL iniciar una sesión cuando recibe en `POST /api/auth/login` el nombre y la contraseña de un usuario activo,
y SHALL responder `204` sin cuerpo. El usuario se compara sin distinguir mayúsculas ni espacios al principio o al
final. La contraseña se compara de forma exacta.

#### Scenario: Credenciales correctas
- **WHEN** se envía `POST /api/auth/login` con el nombre y la contraseña de un usuario activo y un
  token CSRF válido
- **THEN** la respuesta es `204` sin cuerpo
- **AND** la respuesta fija la cookie de sesión y renueva la cookie `XSRF-TOKEN`

#### Scenario: Usuario con otras mayúsculas o espacios
- **WHEN** se envía el nombre de un usuario activo con otras
  mayúsculas o con espacios alrededor, junto a la contraseña correcta
- **THEN** la respuesta es `204`

#### Scenario: Petición incompleta
- **WHEN** se envía `POST /api/auth/login` sin usuario o sin contraseña, o con alguno vacío o más largo de lo permitido
  (usuario hasta 100 caracteres, contraseña hasta 72)
- **THEN** la respuesta es `400` en Problem Details con `code` `VALIDATION_ERROR` y los campos en `errors`
- **AND** el intento no cuenta como fallido

#### Scenario: Se renueva el identificador de sesión
- **WHEN** alguien que ya tenía una cookie de sesión inicia sesión
- **THEN** la sesión autenticada usa un identificador distinto del anterior

### Requirement: Credenciales incorrectas con mensaje genérico
El sistema SHALL rechazar las credenciales incorrectas con `401` en Problem Details, `code` `INVALID_CREDENTIALS` y
el mismo `detail`, falle el usuario, la contraseña o ambos, o esté el usuario desactivado. La respuesta MUST NOT revelar qué
dato ha fallado, ni por
su contenido ni por diferencias apreciables de tiempo.

#### Scenario: Contraseña incorrecta
- **WHEN** se envía un usuario activo con una contraseña incorrecta
- **THEN** la respuesta es `401` con `code` `INVALID_CREDENTIALS`
- **AND** no se crea sesión autenticada

#### Scenario: Usuario inexistente
- **WHEN** se envía un usuario que no existe
- **THEN** la respuesta es idéntica a la de una contraseña incorrecta: `401`, `code` `INVALID_CREDENTIALS` y el mismo
  `detail`

#### Scenario: Usuario desactivado
- **WHEN** se envían el nombre y la contraseña correctos de un usuario desactivado
- **THEN** la respuesta es idéntica a la de una contraseña incorrecta y no se crea sesión

### Requirement: Sesión persistente por dispositivo
El sistema SHALL mantener la sesión de cada dispositivo en una cookie `HttpOnly`, `Secure` (configurable solo para
desarrollo local) y `SameSite=Lax`, con caducidad persistente, y guardar la sesión en el servidor de forma que
sobreviva a reinicios. La sesión SHALL caducar cuando pasen 30 días sin ninguna petición autenticada. Cada petición
autenticada SHALL renovar ese plazo y la caducidad de la cookie.

#### Scenario: Uso dentro del plazo
- **WHEN** se hace una petición autenticada con una sesión cuyo último uso fue hace menos de 30 días
- **THEN** la petición se atiende
- **AND** la respuesta renueva la cookie de sesión con caducidad a 30 días

#### Scenario: 30 días sin uso
- **WHEN** se hace una petición con la cookie de una sesión cuyo último uso fue hace más de 30 días
- **THEN** la respuesta es `401` con `code` `SESSION_EXPIRED`

#### Scenario: Reinicio del servidor
- **WHEN** el backend se reinicia y después llega una petición con una sesión vigente
- **THEN** la petición se atiende sin volver a iniciar sesión

### Requirement: Comprobación de la sesión
El sistema SHALL indicar en `GET /api/auth/me` si la petición tiene una sesión válida: `204` sin cuerpo si la tiene.
Ninguna respuesta del recurso `auth` SHALL incluir el nombre ni otros datos del usuario.

#### Scenario: Con sesión
- **WHEN** se envía `GET /api/auth/me` con una sesión válida
- **THEN** la respuesta es `204` sin cuerpo

#### Scenario: Sin sesión
- **WHEN** se envía `GET /api/auth/me` sin cookie de sesión
- **THEN** la respuesta es `401` en Problem Details con `code` `UNAUTHENTICATED`
- **AND** la respuesta fija la cookie `XSRF-TOKEN`

#### Scenario: Con una sesión que ya no vale
- **WHEN** se envía `GET /api/auth/me` con la cookie de una sesión caducada o cerrada al cambiar la
  contraseña o desactivar al usuario
- **THEN** la respuesta es `401` en Problem Details con `code` `SESSION_EXPIRED`
- **AND** la respuesta expira la cookie de sesión

### Requirement: Propietario autenticado
El sistema SHALL asociar cada sesión a un propietario con el identificador estable (UUID) del
usuario que ha entrado, y SHALL ponerlo a disposición de los casos de uso. Así los datos que se creen en adelante guardan
su `ownerId` y se filtran por él. Si un caso de uso pide el propietario sin sesión, SHALL fallar con
`UNAUTHENTICATED`.

#### Scenario: Propietario de la sesión
- **WHEN** un caso de uso pide el propietario durante una petición autenticada
- **THEN** obtiene el identificador del usuario que inició esa sesión

#### Scenario: Dos usuarios a la vez
- **WHEN** dos usuarios hacen peticiones a la vez, cada uno con su sesión
- **THEN** cada petición obtiene el identificador de su propio usuario

#### Scenario: Configuración incompleta
- **WHEN** no hay usuarios y el backend arranca solo con alguna de las variables `LESSONER_AUTH_*`, o con un hash bcrypt o un
  identificador de propietario no válidos
- **THEN** la aplicación no arranca y el error indica qué variable falta o no es válida

## REMOVED Requirements

### Requirement: Rotación de la contraseña
**Reason**: Los usuarios y sus contraseñas se guardan en la base de datos y se gestionan por comandos, así que el arranque ya
no compara la contraseña configurada con la anterior.
**Migration**: Usar `users set-password <usuario>`, que cierra solo las sesiones de ese usuario (capacidad `users`). El usuario
configurado se importa en el primer arranque.
