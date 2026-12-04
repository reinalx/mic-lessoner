## MODIFIED Requirements

### Requirement: Resumen de una clase
El sistema SHALL devolver en `GET /api/class-sessions/{id}/summary` el resumen de una clase del propietario, esté
finalizada o en curso, con `200` y:
- `session`: la clase, con la misma forma que la respuesta de una clase;
- `durationMinutes`: los minutos entre la hora de inicio y la de fin, contados entre los minutos de reloj que se
  muestran (18:00 → 19:05 son `65`), o `null` mientras la clase está en curso;
- `entryCount`, `errorCount` e `improvementCount`: el número de entradas de la clase y cuántas son errores y mejoras,
  con el mismo criterio que la consulta de las entradas de la clase (mientras las entradas no tengan tipo, toda
  entrada cuenta como error);
- `pendingCount`: cuántas de sus entradas están pendientes de completar, con la misma regla que el campo `pending` de
  cada entrada;
- `topTags`: las etiquetas más repetidas en las entradas de la clase, hasta 3, cada una con `tag` (`id` y
  `name`) y `count`, el número de entradas de la clase que la tienen.

#### Scenario: Resumen de una clase finalizada
- **WHEN** una clase de 18:00 a 19:05 tiene 6 entradas, 2 de ellas pendientes, y el propietario pide su resumen
- **THEN** la respuesta es `200` con la clase, `durationMinutes` `65`, `entryCount` `6`, `errorCount` `6`,
  `improvementCount` `0` y `pendingCount` `2`

#### Scenario: Duración por minutos de reloj
- **WHEN** una clase empezó a las 18:00:40 y terminó a las 19:05:10
- **THEN** `durationMinutes` es `65`

#### Scenario: Clase en curso
- **WHEN** el propietario pide el resumen de su clase en curso
- **THEN** la respuesta es `200` con `session.endedAt` `null` y `durationMinutes` `null`

#### Scenario: Los pendientes siguen a las entradas
- **WHEN** el propietario completa la explicación y las etiquetas de una de las 2 entradas pendientes de la clase y
  vuelve a pedir el resumen
- **THEN** `pendingCount` es `1`
