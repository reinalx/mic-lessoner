## Context

- `main` ya tiene `11-acceso-sesion`: `CurrentOwner`, `OwnerId`, el bean `Clock`, CSRF en `POST`, `PUT`, `PATCH` y
  `DELETE`, y `FunctionalException(error, details)`, que `GlobalExceptionHandler` publica en el campo `details` de
  Problem Details. No hay tabla de usuarios: el único propietario es el de la configuración
  (`lessoner.auth.owner-id`, `AuthProperties.ownerId`), y en los IT es `TestAuth.OWNER_ID`.
- Este change se apoya en dos propuestas aprobadas y aún sin implementar, de las que reutiliza el código y el contrato
  sin redefinirlos:
  - `28-registro-rapido` ([#28](https://github.com/reinalx/mic-lessoner/issues/28#issuecomment-6164730194)): agregado
    `Entry` con `Entry.register(…, now)`, `isPending` derivado (único sitio de la regla) y
    `registrationFingerprint()`; `RegisterEntryHandler` con `insertIfAbsent` y `findByIdempotencyKey`; tabla `entry`;
    esquemas `RegisterEntryRequest` y `Entry`; `EntriesController` y `EntryRestMapper`. Su §6: «`tagIds` opcional en la
    petición (por defecto ninguna) y `tags` en `Entry`; `pending` cambia de regla, no de forma», y los campos que elige
    el cliente en el alta entran en la huella.
  - `37-editar-entrada` ([#37](https://github.com/reinalx/mic-lessoner/issues/37#issuecomment-6168410620)):
    `PATCH /api/entries/{id}` con `EditEntryRequest`, `EntryEdit`, `Entry.edit(edit, now)` (`updatedAt` solo si algo
    cambia), `findForUpdate` y `update`, y `ENTRY_NOT_FOUND(404)`. Su §6: «`EntryEdit.tags: Set<TagId>?`; `tagIds`
    opcional: ausente o `null` conserva, `[]` quita todas y una lista sustituye. Validar que son del propietario».
- `18-entradas-clase-activa` ([#18](https://github.com/reinalx/mic-lessoner/issues/18), se especifica a la vez) añade
  `GET /api/class-sessions/{id}/entries`, que devuelve `Entry[]` con el mismo esquema.
- Sistema visual base, «Fundamentos»: 8 pares fondo/texto con contraste AA «que se asignan en orden a las etiquetas
  nuevas», ya nombrados con 8 etiquetas del catálogo. Los diseños aprobados de la épica #12 usan esos mismos colores
  para esas etiquetas: chip en la tarjeta y en la columna «Etiquetas» de la tabla (#17), «Etiquetas más repetidas» con
  su número y una barra del color de la etiqueta, y chips de selección múltiple con «Más etiquetas» en «Completar
  pendientes» (#20). La SPA ya tiene esos 8 pares en `shared/ui/tagColors.ts`.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato, del que depende la `[FE]` reinalx/spa-lessoner#15, como ampliación aditiva de
  `entries`.
- Que el color de una etiqueta sea estable (no cambie al crear, borrar o reordenar otras) y que el backend no sepa de
  valores hexadecimales.
- Que la regla de «pendiente» y el orden por uso vivan en el dominio, probados sin Spring.
- Dejar a #48 la gestión de etiquetas sin tener que migrar datos.

**Non-Goals:**
- Gestionar etiquetas (#48), filtrar por etiqueta (#55) ni métricas por etiqueta.
- Paginar o buscar etiquetas: el catálogo de un propietario son decenas de filas.

## Decisions

### 1. Contrato de API (`apis/openapi/lessoner/`)

Tag nuevo `tags` (genera `TagsApi`). El path en `v1/services/tags/tags.yml` y los esquemas en
`v1/components/tags/components.yml`.

| Operación | `operationId` | Petición | Respuestas |
|---|---|---|---|
| `GET /api/tags` | `listTags` | — | `200` `Tag[]` · `401 Unauthorized` · `500` |
| `POST /api/entries` (de #28) | `registerEntry` | + `tagIds?` | + `404` `TagNotFoundProblem` (`TAG_NOT_FOUND`) |
| `PATCH /api/entries/{id}` (de #37) | `editEntry` | + `tagIds?` | `404` pasa a ser `ENTRY_NOT_FOUND` o `TAG_NOT_FOUND` |

```yaml
# v1/components/tags/components.yml
schemas:
  TagColor:
    type: string
    description: >
      Key of the tag palette. The SPA maps each key to its background and text colors; the API never sends colors.
    enum: [INDIGO, GREEN, ORANGE, PINK, SKY, PURPLE, YELLOW, TEAL, LIME, CYAN, RED, SLATE]
  Tag:
    type: object
    required: [id, name, color]
    properties:
      id:    { type: string, format: uuid }
      name:  { type: string, example: Preposiciones }
      color: { $ref: '#/components/schemas/TagColor' }
  TagNotFoundProblem:
    description: Some of the tags sent do not exist or belong to another user
    allOf:
      - $ref: '../errors/components.yml#/components/schemas/Problem'
      - type: object
        required: [details]
        properties:
          details:
            type: object
            required: [tagIds]
            properties:
              tagIds: { type: array, minItems: 1, items: { type: string, format: uuid } }

# v1/components/entries/components.yml (additions)
RegisterEntryRequest.properties.tagIds:
  type: array
  items: { type: string, format: uuid }
  description: Tags of the entry. Absent, null or empty, the entry has no tags. Repeated ids count once.
EditEntryRequest.properties.tagIds:
  type: array
  nullable: true
  items: { type: string, format: uuid }
  description: Absent or null keeps the tags, an empty list removes them all and a list replaces them.
Entry.properties.tags:            # and `tags` added to Entry.required
  type: array
  items: { $ref: '../tags/components.yml#/components/schemas/Tag' }
  description: Tags of the entry, ordered by name. Empty when it has none.
Entry.properties.pending.description: True while the entry lacks its explanation or its tags
```

- `GET /api/tags` responde una lista, sin envoltorio ni paginación: es todo el catálogo del propietario, ya ordenado.
  `security` la global (`sessionCookie`); no necesita CSRF.
- Sin `uniqueItems`: el servidor trata `tagIds` como un conjunto, así que los repetidos cuentan una vez en lugar de dar
  `400`. La SPA nunca los repite.
- `tags` es obligatorio en `Entry` (lista vacía y no ausente), como `explanation` es obligatorio y anulable: la forma es
  estable y la SPA no distingue «sin etiquetas» de «sin cargar». Aparece en toda respuesta con `Entry`.
- `TAG_NOT_FOUND(404, "Tag not found")` es un `ErrorCode` nuevo. Se sigue el criterio de #37 para los recursos que
  menciona una petición: un `404` con un código propio, para que la SPA sepa qué falta. En el `PATCH`, `ENTRY_NOT_FOUND`
  (la entrada) y `TAG_NOT_FOUND` (una etiqueta) comparten `404`; el `code` los distingue. `details.tagIds` dice cuáles
  faltan, para que la SPA las quite de la selección.
- Todo es aditivo y cumple las reglas de crecimiento de #28 y #37: el campo nuevo de las peticiones es opcional y su
  ausencia conserva el comportamiento (sin etiquetas al registrar; las mismas al editar).

### 2. Color: una clave de paleta guardada en la etiqueta

**Se guarda, no se deriva.** Derivarlo de la posición o del orden de uso haría que el color de una etiqueta cambiase al
usar, crear o borrar otras, y el criterio pide un color que la distinga en listados y gráficos: tiene que ser estable.
Guardado, además, #48 podrá dejar elegirlo sin migrar nada.

**Se guarda una clave (`TagColor`), no el hexadecimal.** El par fondo/texto y su contraste son decisiones de diseño
que viven en la SPA (`tagColors.ts`), y un cambio de tono o un modo oscuro no tocan el backend ni los datos. La
alternativa de guardar los dos hexadecimales en la API ataría el backend a la paleta y obligaría a migrar datos por
cada ajuste visual.

**12 colores para 12 etiquetas.** El sistema base tiene 8 pares y el catálogo, 12 etiquetas. Repetir 4 colores
(asignación cíclica) dejaría cuatro parejas de etiquetas iguales a la vista, justo lo que el criterio pide evitar, y en
«Etiquetas más repetidas» dos de las tres podrían salir del mismo color. Por eso la paleta pasa a 12 claves: las 8 del
sistema base, en su orden, con las mismas etiquetas que ya les asigna «Fundamentos» (y que usan los diseños aprobados
de #17 y #20), y 4 nuevas para las etiquetas que el sistema base no nombra. Las 4 nuevas son provisionales hasta el
diseño de #46, cuyo alcance incluye la paleta de etiquetas (pregunta abierta 1); se han elegido entre los tonos 100/800
de la misma escala que las 8, con contraste AA, lejos de los tonos ya usados y de los semánticos (error, mejora,
pendiente y éxito):

| Etiqueta | Clave | Origen |
|---|---|---|
| Gramática | `INDIGO` | Fundamentos |
| Tiempos verbales | `GREEN` | Fundamentos |
| Preposiciones | `ORANGE` | Fundamentos |
| Vocabulario | `PINK` | Fundamentos |
| Traducción literal | `SKY` | Fundamentos |
| False friends | `PURPLE` | Fundamentos |
| Orden de palabras | `YELLOW` | Fundamentos |
| Pronunciación | `TEAL` | Fundamentos |
| Artículos | `LIME` | nueva, provisional |
| Collocations | `CYAN` | nueva, provisional |
| Phrasal verbs | `RED` | nueva, provisional |
| Ortografía | `SLATE` | nueva, provisional |

- El orden del `enum` es el de la paleta: la regla «se asignan en orden a las etiquetas nuevas» de «Fundamentos» la
  aplicará #48 con el color menos usado en ese orden. Aquí no se implementa, pero el orden ya queda fijado.
- Si #46 cambia los tonos nuevos, solo cambian los valores de la SPA; si cambia una clave, es un `UPDATE` de `tag.color`
  y el valor del `enum`, antes de que existan etiquetas propias.

### 3. Catálogo inicial: una vez por propietario, al arrancar

- `domain/tag/InitialTagCatalog`: las 12 etiquetas de §2, en el orden del criterio, con `tagsFor(ownerId, now)`.
- Comando `SeedInitialTagCatalog(ownerId)` (en `application/ports/input/commands/seedtagcatalog`), transaccional e
  idempotente: `tagRepository.claimInitialCatalog(ownerId, now)` inserta el propietario en `tag_catalog_seed` con
  `INSERT … ON CONFLICT DO NOTHING`; solo si lo inserta, guarda las 12 etiquetas. Dos ejecuciones a la vez crean un
  único catálogo: la segunda espera al `INSERT` de la primera y no inserta nada.
- `boot` lo lanza al arrancar para el propietario configurado (`ApplicationRunner` con `AuthProperties.ownerId`). Si
  falla, la aplicación no arranca, igual que si fallase Flyway.
- La marca en `tag_catalog_seed` hace que el catálogo no reaparezca nunca: si con #48 se renombra o se borra una
  etiqueta del catálogo, al reiniciar no vuelve.

Alternativas descartadas:
- *Migración Flyway con las 12 filas*: necesita el `owner-id` como *placeholder* de Flyway, ata el esquema a la
  configuración y no serviría para un segundo propietario. El catálogo es una regla de negocio y queda en el dominio.
- *Crearlo en la primera lectura (`GET /api/tags`)*: una consulta que escribe, y el resto de lecturas tendrían que
  hacer lo mismo para no ver un catálogo a medias.
- *Crearlo al iniciar sesión*: las sesiones ya abiertas (duran 30 días) no lo verían hasta volver a entrar.
- *Sin marca, «si no tiene etiquetas»*: con #48, borrar todas las etiquetas las volvería a crear.

El comando recibe el propietario y no usa `CurrentOwner`: corre sin sesión. Con varios propietarios, el alta de un
usuario lo llamaría igual.

### 4. Orden por uso

- «Uso» es el número de entradas del propietario que tienen la etiqueta, desde siempre. Se descarta ponderar lo
  reciente: el criterio dice «las que más uso», y un recuento es predecible y es el mismo número que necesitará #48 para
  avisar de a cuántas entradas afecta borrar una etiqueta.
- `tagRepository.findUsages(ownerId): List<TagUsage>` devuelve cada etiqueta con su recuento en una consulta (`LEFT
  JOIN` de `tag` con `entry_tag` y `GROUP BY`), así que las que no se usan cuentan `0`.
- `TagRanking.byUsage(usages)` (dominio) ordena de más a menos uso y, a igualdad, por nombre: orden alfabético en español
  sin distinguir mayúsculas ni tildes (`Collator` de `es` con fuerza primaria) y, si aun así empatan, por `id`, para que
  el orden sea siempre el mismo. Con todo a `0` (el primer uso), sale alfabético.
- La consulta `ListTags` (en `application/ports/input/queries/listtags`) devuelve las etiquetas ya ordenadas; la
  respuesta no lleva el recuento: la SPA solo necesita el orden y #48 podrá añadirlo sin romper nada.

### 5. Entradas con etiquetas

- **Referencia por identificador.** `Entry` gana `tagIds: Set<TagId>`: las etiquetas son otro agregado, y la entrada
  solo guarda a cuáles apunta. `Entry.register(…, tagIds, now)`; `EntryEdit` gana `tagIds: Set<TagId>?` (`null` = no
  cambia; vacío = quitar todas); `Entry.edit` compara conjuntos, así que reenviar las mismas en otro orden no cambia
  `updatedAt`.
- **Pendiente.** `isPending = explanation == null || tagIds.isEmpty()`. Sigue siendo el único sitio de la regla, y como
  se deriva, se recalcula al editar sin más cambios.
- **Validación de propiedad.** Los handlers de alta y edición cargan las etiquetas pedidas con
  `tagRepository.findAllByIds(ownerId, ids)` (filtra por propietario en la consulta). Si falta alguna, lanzan
  `FunctionalException(TAG_NOT_FOUND, mapOf("tagIds" to faltan))` antes de escribir nada. Una etiqueta de otro
  propietario da lo mismo que una que no existe. En la edición, primero se busca la entrada (`ENTRY_NOT_FOUND`) y
  después las etiquetas.
- **Huella del alta.** `registrationFingerprint()` añade como última parte los `tagIds` ordenados, solo si hay alguno.
  Así la huella de un alta sin etiquetas es idéntica a la de #28, y los reintentos de altas anteriores a este change
  siguen reconociéndose. Mismo contenido y mismas etiquetas → `200`; otras etiquetas con la misma clave → `409
  IDEMPOTENCY_KEY_REUSED`. Como en #37, editar las etiquetas después no cambia la huella.
- **Respuesta con las etiquetas.** Modelo de lectura `TaggedEntry(entry, tags)` en `application/readmodels/entry` y un
  componente `TaggedEntries` que, para una o varias entradas, carga todas sus etiquetas en una sola consulta
  (`findAllByIds` con la unión de los ids) y las ordena por nombre con el mismo comparador de §4. `RegisterEntryHandler`
  devuelve `RegisteredEntry(TaggedEntry, replayed)` y `EditEntryHandler`, `TaggedEntry`; `EntryRestMapper` pasa de
  `TaggedEntry` a `EntryDTO`. Si `ListClassSessionEntries` de #18 ya existe al implementar este change, también usa
  `TaggedEntries`, para que sus entradas lleven `tags` sin consultas por entrada; si #18 llega después, lo usa él.

### 6. Persistencia

`V<AAAAMMDDHHmm>__create_tag.sql`, con marca posterior a la de `entry` (#28):

```sql
CREATE TABLE tag (
    id         UUID        PRIMARY KEY,
    owner_id   UUID        NOT NULL,
    name       VARCHAR(40) NOT NULL,
    color      VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE UNIQUE INDEX uk_tag_owner_name ON tag (owner_id, lower(name));

CREATE TABLE entry_tag (
    entry_id UUID NOT NULL REFERENCES entry (id) ON DELETE CASCADE,
    tag_id   UUID NOT NULL REFERENCES tag (id),
    PRIMARY KEY (entry_id, tag_id)
);
CREATE INDEX ix_entry_tag_tag ON entry_tag (tag_id);

CREATE TABLE tag_catalog_seed (
    owner_id  UUID        PRIMARY KEY,
    seeded_at TIMESTAMPTZ NOT NULL
);
```

- `owner_id` sin clave ajena, como en `entry`: no hay tabla de usuarios.
- `color` sin `CHECK`: el `enum` del dominio lo valida, y ampliar la paleta no exige migrar.
- La unicidad del nombre sin distinguir mayúsculas es la regla de #48; el índice ya la garantiza y el catálogo la
  cumple.
- `entry_tag.tag_id` sin `ON DELETE CASCADE`: qué pasa con las entradas al borrar una etiqueta lo decide #48 (su
  criterio dice que se conservan sin ella, así que su migración o su adaptador borrarán antes las filas de
  `entry_tag`).
- `EntryDb.tagIds`: `@ElementCollection` sobre `entry_tag` (perezosa). `insertIfAbsent` de #28, si inserta la entrada,
  inserta también sus filas de `entry_tag` en la misma transacción; `findByIdempotencyKey`, `findForUpdate` y `update`
  leen y escriben el conjunto. `TagDb`, `TagMapper` (MapStruct, con `ValueObjectMapper` ampliado para `TagId` y
  `TagName`), `TagJpaRepository` (la consulta de uso y la marca nativa con `ON CONFLICT`) y `TagPostgresqlAdapter`.
- `TagName` (dominio) recorta espacios y admite de 1 a 40 caracteres: lo validará #48 para los nombres que escriba el
  usuario; aquí solo lo cumplen las 12 del catálogo.

### 7. Lo que queda preparado para #48

Paleta ordenada en `TagColor`, `TagName`, el índice de unicidad sin mayúsculas, el recuento de uso (`findUsages`) y la
marca del catálogo. #48 añadirá las operaciones de escritura sobre `tags`, la regla de color al crear y el borrado de
las filas de `entry_tag`, sin tocar el contrato de este change.

### 8. Tests

- Dominio: `TagName`; `InitialTagCatalog` (12 nombres del criterio, 12 colores distintos y la tabla de §2);
  `TagRanking` (uso, empate alfabético con tildes y mayúsculas, empate total por `id`); `Entry` (`isPending` con y sin
  etiquetas, huella con etiquetas en cualquier orden, huella sin etiquetas igual a la de #28, `edit` de etiquetas con y
  sin cambios).
- Aplicación (MockK + Instancio): seed que reclama y guarda, y que no guarda si ya estaba; `ListTags` ordenado; alta y
  edición con `TAG_NOT_FOUND` sin escribir nada, y respuesta con las etiquetas.
- Persistencia (`TagRepositoryIT`): marca idempotente también con dos hilos; `findUsages` por propietario, con ceros;
  `findAllByIds` no devuelve las de otro propietario; entradas con `entry_tag` al insertar y al actualizar.
- API y extremo a extremo (`TagsIT`, `EntriesIT`): cada escenario de los specs. Como los IT comparten base de datos,
  `TagsIT` borra antes de cada caso las entradas del propietario de prueba, para que el orden por uso no dependa del
  orden de ejecución.

## Risks / Trade-offs

- [Cuatro colores sin diseño] `LIME`, `CYAN`, `RED` y `SLATE` no están en el sistema visual. → Son claves; #46 decide
  sus tonos en la SPA. Si #46 prefiere quedarse con 8 colores y repetir, el `enum` pierde esas 4 claves y las 4
  etiquetas toman, en orden, las 4 primeras: un cambio de este change antes de implementarlo.
- [Rojo y gris] `RED` está cerca del naranja de los errores, y el fondo de `SLATE` se parece al papel de la app. → El
  chip siempre lleva el nombre y su texto tiene contraste AA; es la primera pregunta para #46.
- [Seed al arrancar] Un propietario que no sea el configurado (p. ej. uno insertado a mano en un IT) no tiene catálogo.
  → Con un único usuario no ocurre; el comando ya está listo para el alta de usuarios si llega.
- [Un `404` en un `POST`] Responder `404` cuando falta un recurso del cuerpo es discutible (otros usan `422`). → Se
  sigue el criterio ya aprobado en #37 y el `code` lo deja claro.
- [Reintento tras borrar una etiqueta] Las etiquetas se validan antes de mirar la clave de idempotencia. Con #48, si
  un alta llegó al servidor, se perdió su respuesta y se borra una de sus etiquetas antes del reintento, este responde
  `TAG_NOT_FOUND` en lugar de `200`; la SPA quita la etiqueta y guarda con una clave nueva, y quedan dos entradas. →
  Necesita tres fallos seguidos; la entrada de más se ve en la lista y se puede eliminar con #41.
- [Cambio de regla de «pendiente»] Las entradas con explicación y sin etiquetas pasan a estar pendientes. → Es lo que
  pide la historia; como `pending` no se guarda, no hay datos que migrar.
- [PR apilada] Depende de #28 y #37 sin implementar. → Rama `feat/47-catalogo-etiquetas` sobre
  `feat/37-editar-entrada`; si sus contratos cambian en la revisión, se rebasa y se ajusta.

## Migration Plan

1. Flyway crea `tag`, `entry_tag` y `tag_catalog_seed`. Al arrancar, el propietario configurado recibe su catálogo.
2. Marcha atrás: revertir el despliegue. Las tablas nuevas no afectan a la versión anterior, que ignora las etiquetas;
   las entradas siguen siendo válidas.

## Open Questions

Para el diseño de [#46](https://github.com/reinalx/mic-lessoner/issues/46); ninguna cambia el contrato ni las tareas:

1. **Paleta**: ¿se aceptan 12 colores con los 4 nuevos (`LIME`, `CYAN`, `RED`, `SLATE`) o se cambian sus tonos? ¿O
   se prefiere quedarse con 8 y repetir (ver riesgos)?
2. **Asignación de los 4 nuevos**: ¿Artículos, Collocations, Phrasal verbs y Ortografía llevan esos colores o se
   reparten de otra forma?
