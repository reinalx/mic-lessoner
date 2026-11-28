## ADDED Requirements

### Requirement: Eliminar una entrada
El sistema SHALL eliminar en `DELETE /api/entries/{id}` la entrada del propietario autenticado, sin pedir confirmación,
y responder `204` sin cuerpo. Si la entrada ya está eliminada y aún se puede recuperar, SHALL volver a responder `204`.
Si no existe, pertenece a otro propietario o ya no se puede recuperar, SHALL responder `404` con el código
`ENTRY_NOT_FOUND`, igual en todos los casos. Un `id` que no sea un UUID MUST responder `400` con `VALIDATION_ERROR`
(`field` `id`). Sin sesión SHALL responder `401`, y sin token CSRF, `403`.

#### Scenario: Eliminar una entrada
- **WHEN** el propietario pide `DELETE /api/entries/{id}` de una de sus entradas
- **THEN** la respuesta es `204` y la entrada deja de aparecer en el listado de entradas

#### Scenario: Repetir la eliminación
- **WHEN** se repite `DELETE /api/entries/{id}` de la entrada que se acaba de eliminar
- **THEN** la respuesta vuelve a ser `204`

#### Scenario: Entrada de otro propietario
- **WHEN** el propietario pide eliminar una entrada de otro propietario
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND` y la entrada sigue intacta

#### Scenario: Entrada inexistente o id no válido
- **WHEN** se pide eliminar un UUID que no es de ninguna entrada, o el `id` `abc`
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND`, o `400` con `VALIDATION_ERROR` y `field` `id`

#### Scenario: Sin sesión o sin CSRF
- **WHEN** se pide `DELETE /api/entries/{id}` sin sesión, o con sesión pero sin token CSRF
- **THEN** la respuesta es `401`, o `403`, y la entrada sigue intacta

### Requirement: Deshacer la eliminación
El sistema SHALL recuperar en `POST /api/entries/{id}/restore` una entrada eliminada del propietario autenticado y
responder `200` con la entrada exactamente como estaba antes de eliminarla: el mismo `id`, textos, explicación,
etiquetas, clase, `occurredAt`, `createdAt` y `updatedAt`, con la misma forma que la respuesta de la edición. La entrada
recuperada SHALL volver a aparecer y a contar en todas partes, en su sitio. Si la entrada no está eliminada, SHALL
responder `200` con ella sin cambiarla. Si no existe, es de otro propietario o ya no se puede recuperar, SHALL
responder `404` con `ENTRY_NOT_FOUND`. Los errores de `id`, sesión y CSRF SHALL ser los mismos que al eliminar.

#### Scenario: Deshacer
- **WHEN** el propietario elimina una entrada de la clase «Clase del vie 21 nov», con explicación y las etiquetas
  «Gramática» y «Tiempos verbales», y pide `POST /api/entries/{id}/restore`
- **THEN** la respuesta es `200` con la entrada igual que antes de eliminarla y vuelve a aparecer en el listado y en
  su clase, en el mismo orden que tenía

#### Scenario: Deshacer dos veces
- **WHEN** se repite `POST /api/entries/{id}/restore` tras recuperarla
- **THEN** la respuesta vuelve a ser `200` con la misma entrada

#### Scenario: Entrada de otro propietario
- **WHEN** el propietario pide recuperar una entrada eliminada de otro propietario
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND` y la entrada sigue eliminada

### Requirement: Solo se puede deshacer la última eliminación
Al eliminar una entrada, cualquier otra entrada eliminada antes por el mismo propietario SHALL quedar eliminada
definitivamente: ya no se puede recuperar y `POST /api/entries/{id}/restore` sobre ella SHALL responder `404` con
`ENTRY_NOT_FOUND`. Eliminar entradas de un propietario MUST NOT afectar a las de otro.

#### Scenario: Eliminar otra entrada
- **WHEN** el propietario elimina la entrada A, después la entrada B, y pide recuperar A
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND`, y recuperar B responde `200`

#### Scenario: Otro propietario
- **WHEN** otro propietario tiene una entrada eliminada y el propietario autenticado elimina una suya
- **THEN** la entrada del otro propietario sigue pudiéndose recuperar

### Requirement: Las entradas eliminadas no aparecen ni cuentan
Mientras una entrada esté eliminada, el sistema MUST NOT devolverla ni contarla en ninguna respuesta: listado de
entradas, entradas de una clase y sus contadores, resumen de una clase (contadores, pendientes y etiquetas más usadas),
listado de clases y sus contadores, orden de uso de las etiquetas, detalle, pendientes y métricas. Editarla SHALL
responder `404` con `ENTRY_NOT_FOUND`.

#### Scenario: Entradas de su clase
- **WHEN** una clase tiene tres entradas, una pendiente, y se elimina la pendiente
- **THEN** `GET /api/class-sessions/{id}/entries` trae dos y el resumen de la clase cuenta dos entradas y ninguna
  pendiente

#### Scenario: Listado de clases
- **WHEN** se elimina una entrada de una clase finalizada
- **THEN** el listado de clases cuenta una entrada menos en esa clase

#### Scenario: Uso de etiquetas
- **WHEN** la única entrada con la etiqueta «Phrasal verbs» se elimina
- **THEN** `GET /api/tags` la ordena como una etiqueta sin usos

#### Scenario: Editar una entrada eliminada
- **WHEN** se pide `PATCH /api/entries/{id}` de una entrada eliminada
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND`
