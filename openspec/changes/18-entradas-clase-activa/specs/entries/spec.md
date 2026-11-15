## ADDED Requirements

### Requirement: Entradas registradas durante una clase en curso
Cuando se registra una entrada con `POST /api/entries` y el propietario autenticado tiene una clase en curso, el
sistema SHALL asociar la entrada a esa clase. Si no tiene ninguna clase en curso, la entrada SHALL quedar sin clase. La
petición MUST NOT permitir indicar la clase: si el cuerpo trae `classSessionId` u otra propiedad con ese fin, SHALL
ignorarla. Una clase de otro propietario MUST NOT recibir entradas.

#### Scenario: Entrada apuntada durante la clase
- **WHEN** el propietario tiene en curso la clase «Clase con Sarah» y registra una entrada
- **THEN** la respuesta es `201` con `classSessionId` igual al `id` de «Clase con Sarah»

#### Scenario: Entrada sin clase en curso
- **WHEN** el propietario no tiene ninguna clase en curso, o todas tienen hora de fin, y registra una entrada
- **THEN** la respuesta es `201` con `classSessionId` `null`

#### Scenario: El cliente intenta elegir la clase
- **WHEN** el propietario tiene una clase en curso y registra una entrada con `classSessionId` igual al `id` de una
  clase suya ya finalizada
- **THEN** la respuesta es `201` con `classSessionId` igual al `id` de la clase en curso

#### Scenario: Clase en curso de otro propietario
- **WHEN** otro propietario tiene una clase en curso y el propietario autenticado, sin clase en curso, registra una
  entrada
- **THEN** la respuesta es `201` con `classSessionId` `null`

### Requirement: Clase de la entrada en la respuesta
El sistema SHALL incluir en cada entrada que devuelve el campo `classSessionId`, con el `id` de la clase a la que
pertenece o `null` si no pertenece a ninguna. El campo SHALL estar siempre presente, aunque valga `null`.

#### Scenario: Reintento tras finalizar la clase
- **WHEN** una entrada se registró durante una clase, esa clase se finaliza y se repite el `POST /api/entries` con la
  misma `Idempotency-Key` y el mismo contenido
- **THEN** la respuesta es `200` con la misma entrada y el mismo `classSessionId` que la primera vez

#### Scenario: Forma estable
- **WHEN** se registra una entrada sin clase en curso
- **THEN** la respuesta incluye la propiedad `classSessionId` con valor `null`

### Requirement: La entrada queda dentro del horario de su clase
El sistema MUST NOT asociar una entrada a una clase cuya hora de fin sea anterior a la fecha de la entrada
(`occurredAt`), tampoco cuando la clase se finaliza o se sustituye por otra en el mismo momento en que se registra la
entrada. En ese caso la entrada queda en la clase que siga en curso al registrarla, o sin clase.

#### Scenario: Finalizar la clase y registrar a la vez
- **WHEN** el propietario empieza otra clase con «Finalizarla y empezar otra» y, a la vez, registra una entrada
- **THEN** la entrada queda en la clase anterior con `occurredAt` no posterior a su hora de fin, o en la nueva con
  `occurredAt` no anterior a su hora de inicio
