# auth Specification

## Purpose
Controlar quién accede a la API de Lessoner. Cubre el acceso del único usuario configurado, el bloqueo por intentos
fallidos, la sesión persistente del dispositivo, el cierre de sesión, la rotación de la contraseña y la
identificación del propietario autenticado.

## Requirements

### Requirement: Acceso con credenciales
El sistema SHALL iniciar una sesión cuando recibe en `POST /api/auth/login` el usuario y la contraseña configurados,
y SHALL responder `204` sin cuerpo. El usuario se compara sin distinguir mayúsculas ni espacios al principio o al
final. La contraseña se compara de forma exacta.

#### Scenario: Credenciales correctas
- **WHEN** se envía `POST /api/auth/login` con el usuario y la contraseña configurados y un token CSRF válido
- **THEN** la respuesta es `204` sin cuerpo
- **AND** la respuesta fija la cookie de sesión y renueva la cookie `XSRF-TOKEN`

#### Scenario: Usuario con otras mayúsculas o espacios
- **WHEN** se envía el usuario configurado con otras mayúsculas o con espacios alrededor, junto a la contraseña correcta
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
el mismo `detail`, falle el usuario, la contraseña o ambos. La respuesta MUST NOT revelar qué dato ha fallado, ni por
su contenido ni por diferencias apreciables de tiempo.

#### Scenario: Contraseña incorrecta
- **WHEN** se envía el usuario configurado con una contraseña incorrecta
- **THEN** la respuesta es `401` con `code` `INVALID_CREDENTIALS`
- **AND** no se crea sesión autenticada

#### Scenario: Usuario inexistente
- **WHEN** se envía un usuario distinto del configurado
- **THEN** la respuesta es idéntica a la de una contraseña incorrecta: `401`, `code` `INVALID_CREDENTIALS` y el mismo
  `detail`

### Requirement: Bloqueo tras intentos fallidos
El sistema SHALL contar los intentos fallidos seguidos de cada usuario normalizado. Al quinto, SHALL bloquear el
acceso de ese usuario durante 15 minutos. Mientras dure el bloqueo, SHALL responder a todo intento de ese usuario
con `429` en Problem Details, `code` `LOGIN_LOCKED` y `details.retryAfterSeconds`, los segundos que faltan
redondeados hacia arriba. No comprobará las credenciales. Un acceso correcto pone el contador a cero, y al terminar
el bloqueo el contador vuelve a empezar. Los intentos concurrentes MUST NOT permitir superar el límite. El bloqueo no
cierra las sesiones ya iniciadas.

#### Scenario: Quinto intento fallido seguido
- **WHEN** se envía el quinto intento fallido seguido de un usuario
- **THEN** la respuesta es `429` con `code` `LOGIN_LOCKED` y `details.retryAfterSeconds` igual a `900`

#### Scenario: Credenciales correctas durante el bloqueo
- **WHEN** se envían credenciales correctas mientras el usuario está bloqueado
- **THEN** la respuesta es `429` con `code` `LOGIN_LOCKED` y los segundos que faltan
- **AND** no se crea sesión
- **AND** el bloqueo no se alarga

#### Scenario: Un acceso correcto reinicia el contador
- **WHEN** tras cuatro intentos fallidos seguidos se accede con credenciales correctas, y después se falla una vez
- **THEN** ese último fallo responde `401` con `code` `INVALID_CREDENTIALS`, no `429`

#### Scenario: Fin del bloqueo
- **WHEN** han pasado 15 minutos desde el quinto fallo
- **THEN** se vuelve a aceptar el acceso con credenciales correctas
- **AND** un nuevo fallo cuenta como el primero de una serie

#### Scenario: Intentos simultáneos
- **WHEN** llegan a la vez más de cinco intentos fallidos del mismo usuario
- **THEN** como mucho cinco se evalúan como `401` o como el `429` que inicia el bloqueo, y el resto responde `429`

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
- **WHEN** el backend se reinicia sin cambiar la contraseña configurada y después llega una petición con una sesión
  vigente
- **THEN** la petición se atiende sin volver a iniciar sesión

### Requirement: Cierre de sesión
El sistema SHALL cerrar la sesión del dispositivo actual cuando recibe `POST /api/auth/logout`, invalidándola en el
servidor y expirando su cookie. SHALL responder siempre `204` y expirar la cookie de sesión, haya sesión o no. El
cierre MUST NOT afectar a las sesiones de otros dispositivos.

#### Scenario: Cerrar sesión
- **WHEN** se envía `POST /api/auth/logout` con sesión y un token CSRF válido
- **THEN** la respuesta es `204`, expira la cookie de sesión y renueva la cookie `XSRF-TOKEN`
- **AND** una petición posterior con la cookie de sesión anterior responde `401`

#### Scenario: Cerrar sesión sin sesión
- **WHEN** se envía `POST /api/auth/logout` sin sesión o con una sesión ya caducada, con un token CSRF válido
- **THEN** la respuesta es `204` y expira la cookie de sesión

#### Scenario: Otro dispositivo sigue dentro
- **WHEN** hay dos sesiones abiertas y se cierra una
- **THEN** la otra sigue atendiendo peticiones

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
- **WHEN** se envía `GET /api/auth/me` con la cookie de una sesión caducada o cerrada por una rotación
- **THEN** la respuesta es `401` en Problem Details con `code` `SESSION_EXPIRED`
- **AND** la respuesta expira la cookie de sesión

### Requirement: Rotación de la contraseña
El sistema SHALL tomar el usuario y el hash bcrypt de la contraseña de la configuración, sin ofrecer ninguna operación
para cambiarlos. Al arrancar, si el hash configurado es distinto del que había en el arranque anterior, SHALL cerrar
todas las sesiones abiertas antes de atender ninguna petición. Si el hash no ha cambiado, SHALL conservarlas.

#### Scenario: Arranque con una contraseña nueva
- **WHEN** hay sesiones abiertas en varios dispositivos y el backend arranca con un hash de contraseña distinto
- **THEN** cualquier petición con esas sesiones responde `401` con `code` `SESSION_EXPIRED`
- **AND** el acceso con la contraseña nueva responde `204` y con la anterior, `401` con `code` `INVALID_CREDENTIALS`

#### Scenario: Arranque con la misma contraseña
- **WHEN** el backend arranca con el mismo hash de contraseña que en el arranque anterior
- **THEN** las sesiones abiertas siguen atendiendo peticiones

### Requirement: API protegida
El sistema SHALL exigir una sesión válida en toda ruta bajo `/api`, salvo `POST /api/auth/login` y `POST
/api/auth/logout`. Sin sesión, SHALL responder `401` en Problem Details: con `code` `SESSION_EXPIRED` y expirando la
cookie si la petición trae una sesión que ya no existe o ha caducado, y con `code` `UNAUTHENTICATED` en otro caso. El
health check `/actuator/health` SHALL seguir siendo público, y cualquier otra ruta fuera de `/api` SHALL denegarse.

#### Scenario: Recurso sin sesión
- **WHEN** se pide cualquier recurso de `/api` distinto de `login` y `logout` sin cookie de sesión
- **THEN** la respuesta es `401` con `Content-Type` `application/problem+json` y `code` `UNAUTHENTICATED`

#### Scenario: Recurso con una sesión que ya no vale
- **WHEN** se pide un recurso de `/api` con la cookie de una sesión que ya no existe
- **THEN** la respuesta es `401` con `code` `SESSION_EXPIRED` y expira la cookie de sesión

#### Scenario: Health check
- **WHEN** se pide `/actuator/health` sin sesión
- **THEN** la respuesta es `200`

### Requirement: Protección CSRF
El sistema SHALL emitir el token CSRF en una cookie `XSRF-TOKEN` legible desde JavaScript (no `HttpOnly`, `Secure`
configurable y `SameSite=Lax`) en las respuestas de `/api`. SHALL renovarlo al iniciar y al cerrar sesión. Toda
petición `POST`, `PUT`, `PATCH` o `DELETE` a `/api`, incluidos `login` y `logout`, SHALL llevar ese valor en la
cabecera `X-XSRF-TOKEN`. Si falta o no coincide, SHALL responder `403` en Problem Details con `code`
`ACCESS_DENIED`.

#### Scenario: Petición sin token CSRF
- **WHEN** se envía `POST /api/auth/login` sin la cabecera `X-XSRF-TOKEN`
- **THEN** la respuesta es `403` con `code` `ACCESS_DENIED`
- **AND** el intento no cuenta como fallido

#### Scenario: Petición sin cookie CSRF
- **WHEN** se envía `POST /api/auth/login` sin la cookie `XSRF-TOKEN`
- **THEN** la respuesta es `403` con `code` `ACCESS_DENIED` y fija una cookie `XSRF-TOKEN` nueva, con la que el
  siguiente intento se procesa

#### Scenario: Petición con token CSRF
- **WHEN** se envía `POST /api/auth/login` con la cabecera `X-XSRF-TOKEN` igual a la cookie `XSRF-TOKEN`
- **THEN** la petición se procesa

### Requirement: Propietario autenticado
El sistema SHALL asociar cada sesión a un propietario con un identificador estable (UUID) que se configura junto a
las credenciales, y SHALL ponerlo a disposición de los casos de uso. Así los datos que se creen en adelante guardan
su `ownerId` y se filtran por él. Si un caso de uso pide el propietario sin sesión, SHALL fallar con
`UNAUTHENTICATED`.

#### Scenario: Propietario de la sesión
- **WHEN** un caso de uso pide el propietario durante una petición autenticada
- **THEN** obtiene el identificador configurado en `LESSONER_AUTH_OWNER_ID`

#### Scenario: Configuración incompleta
- **WHEN** el backend arranca sin usuario, sin hash bcrypt válido o sin identificador de propietario configurados
- **THEN** el arranque falla con un error que indica la variable que falta o no es válida
