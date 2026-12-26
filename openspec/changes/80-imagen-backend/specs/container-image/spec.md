## ADDED Requirements

### Requirement: Imagen lista para arrancar

El sistema SHALL ofrecer una imagen Docker del backend para Intel y ARM que funcione sin instalar Java ni compilar. Al
arrancar MUST crear o actualizar el esquema de la base de datos. El proceso MUST NOT ejecutarse como root.

#### Scenario: Base de datos vacía
- **WHEN** se arranca la imagen con un PostgreSQL vacío, en Intel o en ARM
- **THEN** crea el esquema y queda lista para recibir peticiones

#### Scenario: Base de datos de una versión anterior
- **WHEN** se arranca la imagen con los datos de una versión anterior
- **THEN** aplica las migraciones pendientes y conserva los datos

#### Scenario: Gestión de usuarios
- **WHEN** quien administra la instalación ejecuta el comando `users` dentro del contenedor en marcha
- **THEN** el comando funciona sin reiniciar el backend

### Requirement: Estado de salud

La imagen SHALL informar a Docker de si el backend puede atender peticiones, incluido el acceso a la base de datos.

#### Scenario: Backend listo
- **WHEN** el backend ha arrancado y llega a la base de datos
- **THEN** Docker muestra el contenedor como `healthy`

#### Scenario: Base de datos caída
- **WHEN** el backend deja de llegar a la base de datos
- **THEN** Docker acaba mostrando el contenedor como `unhealthy`

### Requirement: Configuración sin secretos en la imagen

Toda la configuración SHALL llegar por variables de entorno, documentadas en el README. La imagen MUST NOT contener
contraseñas, claves ni ficheros `.env`.

#### Scenario: Conexión a la base de datos
- **WHEN** se arranca con `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`
- **THEN** el backend usa esa base de datos

#### Scenario: Fichero de entorno en el repo local
- **WHEN** se construye la imagen en una copia del repo que contiene un `.env`
- **THEN** el fichero no está en la imagen

### Requirement: Funcionamiento detrás del proxy

El backend SHALL usar el protocolo y el nombre con los que entró el usuario cuando un proxy de una red privada se los
indique. MUST ignorarlos si la petición llega de una dirección pública.

#### Scenario: Entrada por HTTPS
- **WHEN** el usuario entra por HTTPS a través del proxy e inicia una clase
- **THEN** la dirección de la clase creada que devuelve la API empieza por `https://` y lleva el nombre que usó el usuario

#### Scenario: Cookies de sesión
- **WHEN** el usuario inicia sesión a través del proxy
- **THEN** las cookies llevan `Secure` y `SameSite=Lax`

### Requirement: Publicación en cada merge

Cada merge a `main` con la CI en verde SHALL publicar la imagen para Intel y ARM en GitHub Container Registry, con las
etiquetas `latest` y el commit. La imagen MUST contener el mismo jar que ha pasado los tests. `latest` MUST NOT retroceder a
un commit anterior.

#### Scenario: CI en verde
- **WHEN** se mergea una PR y la CI de `main` termina en verde
- **THEN** `latest` y la etiqueta de ese commit apuntan a la imagen nueva

#### Scenario: CI en rojo
- **WHEN** fallan los tests o la imagen no arranca en alguna de las dos arquitecturas
- **THEN** no se publica nada y `latest` no cambia

#### Scenario: Pull request
- **WHEN** se abre o actualiza una PR
- **THEN** la CI construye y arranca la imagen, pero no la publica

#### Scenario: Descarga
- **WHEN** alguien sin sesión en GitHub descarga la imagen
- **THEN** la obtiene
