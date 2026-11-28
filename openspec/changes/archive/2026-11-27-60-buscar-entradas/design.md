## Context

- Este change va encima de changes aún sin implementar (ver proposal.md, Impact):
  - `54-ver-entradas-tabla` (#54): `GET /api/entries` (`listEntries`, `page`/`size`, `EntryPage`), `ListEntriesHandler`
    con `TaggedEntries`, `EntryRepository.findPage` y el predicado único `listedBy` que comparten el recuento, los ids
    paginados y la carga con etiquetas.
  - `40-pendientes-completar` (#40): `EntryFilters(pending)` y `ListEntriesQuery(filters, page, size) :
    SearchQuery<EntryFilters>`; `EntryRepository.count(ownerId, filters)`.
  - `57-filtrar-entradas` (#57): `EntryFilters` gana periodo, tipo, etiquetas y clase; `listedBy` compone una
    condición por filtro con `ExpressionUtils.allOf`, y las etiquetas se filtran con una subconsulta que no duplica
    filas. Prevé que #60 sume el texto en `EntryFilters` y en `listedBy`.
  - `43-…` (#43): borrado lógico con `@SQLRestriction` en `EntryDb`; se aplica solo porque la búsqueda va en JPQL sobre
    `EntryDb`, sin SQL nativo.
- Esquema: `entry.original_text` (500), `corrected_text` (500), `explanation` (2000, nullable); `tag.name` (40) por
  propietario; `class_session.title` (120, nullable: una clase puede no tener título); `entry_tag (entry_id, tag_id)`.
  PostgreSQL 16 (Testcontainers y `compose`). No hay ninguna extensión instalada.
- La SPA usa cadenas UTF-16 (JavaScript) y Kotlin también: los desplazamientos calculados en Kotlin valen tal cual en
  la SPA.
- Diseño: mesas `H58-*` (`<!-- design: 59 -->`): subrayado gris de la palabra «expected» al buscar «expectd», en la
  frase original, dentro del marcador amarillo de la forma correcta y en la explicación; y, por la propuesta v2, en el
  chip de la etiqueta que coincide.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato (`q` y `highlights`), del que depende reinalx/spa-lessoner#19, sin cambiar `Entry`.
- Una única regla de coincidencia, con la misma definición en PostgreSQL (qué entradas salen) y en `domain` (qué
  tramos se subrayan), comprobada con la misma tabla de casos en los dos lados.
- Sumar la búsqueda como una condición más de `listedBy`, sin duplicar filas y sin consultas por entrada.

**Non-Goals:**
- Relevancia, sugerencias o autocompletado.
- Índices de texto: el volumen de un propietario no los necesita y la regla no los aprovecharía (§3).

## Decisions

### 1. Contrato de API

En `get` de `v1/services/entries/entries.yml`:

```yaml
- name: q
  in: query
  required: false
  description: >
    Text to search in the original sentence, the correct form, the explanation, the tag names and the class session
    title. Case and accent insensitive, tolerant to small typos. Trimmed and with inner spaces collapsed; it must then
    have between 2 and 100 characters.
  schema: { type: string, maxLength: 200 }
```

`maxLength: 200` en el esquema solo corta abusos; la regla de 2 a 100 caracteres útiles la aplica el controlador
tras normalizar (`InvalidRequestParameterException("q")` → `400 VALIDATION_ERROR` con el campo `q`), porque el esquema
no puede expresar «sin contar los espacios».

En `v1/components/entries/components.yml` (registrados en `openapi-rest.yml`):

```yaml
EntryPage:
  # ... items, page, size, totalElements, totalPages (de #54), sin cambios
  properties:
    highlights:
      type: array
      description: >
        Only when q is sent: one element per entry in items, in the same order, with the ranges that match the search.
      items: { $ref: '#/components/schemas/EntryHighlight' }
EntryHighlight:
  type: object
  required: [entryId, originalText, correctedText, explanation, tags]
  properties:
    entryId: { type: string, format: uuid }
    originalText: { type: array, items: { $ref: '#/components/schemas/TextRange' } }
    correctedText: { type: array, items: { $ref: '#/components/schemas/TextRange' } }
    explanation: { type: array, items: { $ref: '#/components/schemas/TextRange' } }
    tags:
      type: array
      description: Only the tags whose name matches
      items: { $ref: '#/components/schemas/TagHighlight' }
TagHighlight:
  type: object
  required: [tagId, ranges]
  properties:
    tagId: { type: string, format: uuid }
    ranges: { type: array, minItems: 1, items: { $ref: '#/components/schemas/TextRange' } }
TextRange:
  type: object
  required: [start, end]
  description: UTF-16 code unit offsets in the text as returned; start inclusive, end exclusive
  properties:
    start: { type: integer, format: int32, minimum: 0 }
    end: { type: integer, format: int32, minimum: 1 }
```

- `highlights` va aparte de `items` para no tocar `Entry`, que comparten el alta, la edición y el detalle. La SPA los
  une por `entryId`.
- Alternativa descartada: que la SPA calcule el subrayado con su propia copia de la regla. Duplicaría la tolerancia en
  otro repo y otro lenguaje; un cambio de umbral podría dejar resultados sin subrayar o subrayar palabras que el
  servidor no consideró. Con los tramos del servidor, la SPA solo pinta.
- Alternativa descartada: devolver la búsqueda normalizada para que la SPA busque la subcadena. No sirve para las
  coincidencias con errores («expectd» no está en «expected»).

### 2. Regla de coincidencia

Normalizar (`fold`): minúsculas y sin marcas diacríticas. Palabras: tramos de letras, dígitos y apóstrofo del texto
normalizado.

Un texto coincide con la búsqueda `q` si:
1. el texto normalizado contiene `q` normalizada (coincidencia exacta, cualquier longitud), o
2. `q` tiene al menos una palabra y **cada** palabra `t` de `q` encaja con alguna palabra `w` del texto:
   - `w` empieza por `t`, o
   - `t` tiene 5 letras o más y `osa(t, w) ≤ k` u `osa(t, prefijo de w de la longitud de t) ≤ k`, con `k = 1` si `t`
     tiene de 5 a 7 letras y `k = 2` si tiene 8 o más.

`osa` es la distancia de Damerau-Levenshtein restringida (*optimal string alignment*): letra cambiada, de más, de menos
o dos seguidas intercambiadas cuentan 1. Una entrada sale si coincide cualquiera de sus tres textos, el nombre de alguna
de sus etiquetas o el título de su clase; cada texto se evalúa por separado (las palabras no se mezclan entre campos).

Por qué así y no con trigramas (`pg_trgm`), que sugerían las notas técnicas: medido en PostgreSQL 16, el ejemplo de los
criterios de aceptación da `similarity('recieve','receive') = 0,33` y `word_similarity = 0,375`, mientras que dos
palabras sin relación como «cat» y «car» dan `0,5`. No hay umbral de trigramas que encuentre «recieve» sin traer ruido en
palabras cortas. La distancia de edición sí expresa exactamente «una o dos letras cambiadas, de más o de menos», y con
la transposición contando 1, «recieve» y «freind» quedan a un error. Se sigue resolviendo todo en PostgreSQL, con dos
extensiones que vienen con él (`unaccent` y `fuzzystrmatch`), sin servicios nuevos.

Umbrales: «moderada» con 1 error en palabras de 5 a 7 letras y 2 desde 8 deja dentro «recieve», «expectd», «explaned»
y «freind», y fuera «should»/«could», «people»/«purple» y «cat»/«car» (comprobado con el prototipo de §3). El comienzo
de palabra (`w` empieza por `t`, y la tolerancia sobre el prefijo) hace que los resultados sigan saliendo mientras se
escribe y que «recieve» encuentre también «received».

### 3. Persistencia (`infrastructure/lessoner-postgresql`)

Migración `V<AAAAMMDDHHmm>__add_entry_search.sql`, posterior a las de #54, #31 y #43:

```sql
CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE EXTENSION IF NOT EXISTS fuzzystrmatch;

CREATE FUNCTION lessoner_fold(value text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
AS $$ SELECT lower(public.unaccent('public.unaccent'::regdictionary, value)) $$;

-- OSA acotada: atajos con levenshtein_less_equal (C) y matriz solo cuando puede haber transposiciones
CREATE FUNCTION lessoner_typo_within(a text, b text, k int) RETURNS boolean
    LANGUAGE plpgsql IMMUTABLE STRICT PARALLEL SAFE AS $$ ... $$;

CREATE FUNCTION lessoner_text_matches(value text, query text) RETURNS boolean
    LANGUAGE sql STABLE PARALLEL SAFE AS $$ ... $$;
```

- `lessoner_typo_within`: falso si la diferencia de longitudes supera `k`; verdadero si
  `levenshtein_less_equal(a, b, k) <= k`; falso si `levenshtein_less_equal(a, b, 2k) > 2k` (cada transposición vale 2
  en Levenshtein); si no, matriz OSA de `length(a) × length(b)`.
- `lessoner_text_matches`: §2 con `strpos` para la exacta, `regexp_split_to_table(…, '[^[:alnum:]'']+')` para las
  palabras, `starts_with` y `lessoner_typo_within`. `value` nulo → falso.
- Las tres funciones y la regla ya se han probado en un prototipo contra los casos de la spec (todos con el resultado
  esperado); la implementación parte de él y lo cubre con `EntrySearchSqlIT`.
- `unaccent` y `fuzzystrmatch` son extensiones de confianza desde PostgreSQL 13: el usuario de Flyway las crea con el
  privilegio `CREATE` sobre la base, sin superusuario.

Condición en `listedBy` (la de #57 más una línea):

```kotlin
filters.search?.let { searchedBy(ownerId, it) },
```

```kotlin
private fun searchedBy(ownerId: OwnerId, search: EntrySearch): Predicate =
    ExpressionUtils.anyOf(
        textMatches(ENTRY.originalText, search),
        textMatches(ENTRY.correctedText, search),
        textMatches(ENTRY.explanation, search),
        ENTRY.tagIds.any().`in`(
            JPAExpressions.select(TAG.id).from(TAG)
                .where(TAG.ownerId.eq(ownerId.value), textMatches(TAG.name, search)),
        ),
        ENTRY.classSessionId.`in`(
            JPAExpressions.select(CLASS_SESSION.id).from(CLASS_SESSION)
                .where(CLASS_SESSION.ownerId.eq(ownerId.value), textMatches(CLASS_SESSION.title, search)),
        ),
    )

private fun textMatches(text: StringPath, search: EntrySearch): BooleanExpression =
    Expressions.booleanTemplate("function('lessoner_text_matches', {0}, {1}) = true", text, search.value)
```

- Etiquetas y clase con subconsultas `in`, no con `join`: no duplican filas, así que el recuento y `offset/limit`
  siguen siendo exactos. Las subconsultas de etiquetas y clases del propietario no dependen de la fila: PostgreSQL las
  evalúa una vez (`hashed SubPlan`), así que la regla se aplica una vez por etiqueta y por clase, no por entrada. El IT
  lo comprueba con el SQL registrado; si Hibernate traduce `tagIds.any().in(...)` como `join`, se escribe la
  subconsulta `exists` explícita sobre `entry_tag`, como prevé #57.
- Si `function('lessoner_text_matches', …)` no resuelve el tipo booleano, se registra la función con un
  `FunctionContributor` de Hibernate (`StandardBasicTypes.BOOLEAN`) en el módulo de PostgreSQL.
- Sin índices nuevos: la búsqueda va siempre acotada por `owner_id` (índice de #54) y la regla con tolerancia no puede
  usar un índice GIN de trigramas (la condición es un `OR` de funciones). Con cientos o pocos miles de entradas de un
  propietario, el recorrido es de milisegundos; se revisará con `EXPLAIN ANALYZE` si el volumen crece (Risks).

### 4. Dominio (`domain/entry/search`)

- `EntrySearch` (value object): `of(raw: String)` quita los espacios de los extremos, une los seguidos y valida 2..100
  con `require` (el controlador ya lo ha comprobado; es una defensa). Expone `value` y `rangesIn(text: String?):
  List<TextRange>`.
- `TextFold`: normaliza carácter a carácter (NFD, sin `\p{M}`, minúsculas con `Locale.ROOT`, y los casos de `unaccent`
  que NFD no descompone y pueden aparecer: «ß»→«ss», «æ»→«ae», «œ»→«oe», «ø»→«o», «ł»→«l», «đ»→«d») y guarda, para
  cada carácter normalizado, el índice del carácter original, de modo que un tramo del texto normalizado se traduce a
  desplazamientos UTF-16 del texto original.
- `TypoTolerance`: `maxErrors(token)` (0 por debajo de 5 letras, 1 de 5 a 7, 2 desde 8) y `osaWithin(a, b, k)`.
- `rangesIn`: si hay coincidencia exacta, un tramo por aparición (sin solaparse); si no, si encajan todas las palabras
  de la búsqueda, un tramo por cada palabra del texto que encaja con alguna; si no, vacío.
- `TextRange(start, end)` con `require(start in 0 until end)`.
- Tests unitarios con la tabla de casos de la spec (exactas, mayúsculas, tildes, errores, palabras cortas, demasiados
  errores, campos separados, tramos con tildes y con «ß»).

### 5. Casos de uso (`application`)

- `EntryFilters` (de #40/#57) gana `search: EntrySearch? = null`. `ListEntriesQuery`, `findPage` y `count` no cambian
  de firma.
- `ListEntriesHandler` devuelve `SearchResult<ListedEntry>`, con `ListedEntry(entry: TaggedEntry, highlight:
  EntryHighlight?)`: sin búsqueda, `highlight = null`; con búsqueda, `EntryHighlight` con `search.rangesIn` sobre
  `originalText`, `correctedText` y `explanation`, y un `TagHighlight` por cada etiqueta cuyo nombre da tramos. No hay
  consultas nuevas: los textos y las etiquetas ya llegan en `TaggedEntry`.
- El título de la clase no se consulta para los tramos: la lista no lo muestra (propuesta v2).

### 6. API REST (`api-rest`)

- `EntriesController.listEntries(…, q)`: si llega `q`, normaliza los espacios y, fuera de 2..100,
  `InvalidRequestParameterException("q")`; si no, `EntryFilters(search = EntrySearch.of(q), …)` con el `toFilters` de
  `EntryRestMapper` (#57).
- `EntryRestMapper.toPageDto` mapea `items` desde `ListedEntry.entry` y, si la consulta llevaba búsqueda,
  `highlights` en el mismo orden; si no, `highlights = null` (no se serializa).

### 7. Coherencia entre las dos implementaciones

`EntrySearchConsistencyIT` (Testcontainers) recorre la misma tabla de casos `(texto, búsqueda, coincide)` con
`lessoner_text_matches` y con `EntrySearch.rangesIn(texto).isNotEmpty()`, y falla si discrepan. Así un cambio en un lado
sin el otro rompe el build.

### 8. PRs

Una PR apilada sobre la rama de reinalx/mic-lessoner#57 (o de #40 si #57 no ha empezado; se rebasa con `--onto` cuando
#57 entre): contrato (primer commit tras el change), dominio, migración y persistencia, casos de uso, API e IT.

## Risks / Trade-offs

- [Coste por fila de la regla con tolerancia] → la exacta (`strpos`) va primero y corta; la matriz OSA solo se calcula
  cuando `levenshtein_less_equal` (en C) no decide; las etiquetas y las clases se evalúan una vez. Si con miles de
  entradas la respuesta pasa de unos 200 ms, se añade una columna generada con el texto normalizado o un prefiltro.
- [La normalización de PostgreSQL (`unaccent`) y la de Kotlin no son idénticas para letras raras] → Kotlin cubre las de
  `unaccent` que aparecen en inglés y español y las de §4; el IT de coherencia las incluye. Si una entrada sale sin
  subrayado por una letra no cubierta, se ve igual en la lista, solo sin subrayar.
- [Ruido residual] → palabras de 5 a 7 letras con un error pueden traer vecinas («receive»/«relieve»). Es el margen
  acordado («moderada»); los umbrales están en un solo sitio por lado y el IT de coherencia obliga a cambiar los dos.
- [Desviación de las notas técnicas (trigramas)] → se mantiene «en PostgreSQL y sin tildes», pero con distancia de
  edición en vez de trigramas, por los números de §2. Se documenta en la PR.
- [#54, #40 y #57 sin implementar] → se apila y se rebasa; mientras, la `[FE]` trabaja con MSW desde este contrato.

## Migration Plan

Extensiones y funciones nuevas, sin cambios de tablas ni de datos. Rollback: retirar `q` y `highlights` (la SPA de
reinalx/spa-lessoner#19 depende de ellos) y `DROP FUNCTION` de las tres funciones; las extensiones pueden quedarse.
