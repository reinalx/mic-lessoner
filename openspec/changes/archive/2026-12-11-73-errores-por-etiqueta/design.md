## Context

Ver proposal.md (Why). Lo que ya existe y condiciona el diseño (leído en `origin/main`, con #67 mergeado en #136):

- `domain/metrics`: `DateRange` (`days`, `start(zone)`, `end(zone)` exclusivo), `PeriodCounts`, `PeriodMetrics.of(counts)`
  con `hasData` (`errors + improvements + classes > 0`) y `Trend`. `MetricsRepository.countBetween(ownerId, start, end)`
  en `MetricsPostgresqlAdapter` (QueryDSL; las eliminadas quedan fuera por `@SQLRestriction` de `EntryDb`).
- `MetricsController` implementa `MetricsApi`, valida la zona con `regionZone(timeZone)` y lanza
  `InvalidRequestParameterException(campo)` si un tramo acaba antes de empezar. `GlobalExceptionHandler` ya responde
  `400 VALIDATION_ERROR` con el campo si falta un parámetro o no se puede convertir.
- `EntryDb.tagIds` es un `@ElementCollection` sobre `entry_tag` (clave `entry_id, tag_id`). El filtro por etiquetas del
  listado (`EntryPostgresqlAdapter.taggedWithAny`) solo casa con etiquetas no eliminadas (`activeTagIds`) y el criterio
  de pendiente usa `ENTRY.tagIds.isEmpty`.
- `Tag` (dominio) con `isDeleted` y `Tag.BY_NAME` (collator español, fuerza primaria, y desempate por id);
  `TagRepository.findAllByIds(ownerId, ids)`. El resumen de una clase ya descarta las etiquetas eliminadas
  (`ClassSessionSummary.topTags`), y `GET /api/tags` y los filtros de la SPA tampoco las muestran.
- Las entradas eliminadas de una etiqueta siguen en `entry_tag`; las etiquetas eliminadas siguen en las entradas.

## Goals / Non-Goals

**Goals:**
- Un único endpoint con todo lo que pinta la sección «Por tipo de error»: ranking, veredictos y destacados, con las
  reglas de juicio en el dominio y sus tests, como el resumen.
- Mismos tramos, mismo criterio de conteo y mismo «sin datos de comparación» que el resumen, para que las cifras
  cuadren entre secciones y con Registros.
- Que tocar una etiqueta abra en Registros exactamente sus errores: filtro «sin etiquetas» en el listado.

**Non-Goals:**
- Calcular el periodo de comparación en el servidor (lo manda la SPA, como en el resumen).
- Optimizar las consultas más allá de lo que pide el volumen de un único usuario.

## Decisions

### 1. Endpoint propio con los dos tramos explícitos

`GET /api/metrics/errors-by-tag?from&to&compareFrom&compareTo&timeZone`, todos obligatorios, `operationId:
getErrorsByTag`, tag `metrics`, `security: sessionCookie`. Respuestas `200 ErrorsByTag`, `400 BadRequest`,
`401 Unauthorized`, `500 InternalServerError`.

- Mismos parámetros que el resumen: la SPA ya tiene los tramos resueltos (`useMetricsSummary`) y la sección compara con
  el mismo periodo que el resumen, también cuando el usuario edita la comparación en «Elegir fechas».
- Un endpoint aparte y no un campo más del resumen: la historia pide que la sección cargue y falle por separado, y así
  el resumen no paga estas consultas.
- `errors-by-tag` en lugar del `tags` del alcance inicial: solo cuenta errores y no se confunde con `GET /api/tags`.

### 2. Contrato

```yaml
ErrorsByTag:          # todos required
  period:           DateRange
  comparisonPeriod: DateRange
  errors:           int32 ≥ 0          # errores del periodo, cada entrada una vez
  previousErrors:   int32 ≥ 0 | null   # null si la comparación no tiene datos
  tags:             TagErrors[]        # ranking
  mostErrors:       TagErrors[]        # ≤ 3
  mostImproved:     TagErrors[]        # ≤ 3; [] sin comparación

TagErrors:            # todos required
  tag:            Tag | null           # {id, name}; null = «Sin etiqueta»
  errors:         int32 ≥ 0
  previousErrors: int32 ≥ 0 | null
  trend:          TagTrend | null      # null sin comparación

TagTrend: enum [UP, DOWN, SAME, NEW]
```

- Se reutilizan `DateRange` (metrics) y `Tag` (tags, `{id, name}`). Los anulables con `$ref` van con
  `allOf: [$ref] + nullable: true`, como el resto del contrato (OpenAPI 3.0.3).
- `tag: null` para «Sin etiqueta» en vez de un id ficticio: el texto lo pone la SPA y no hay riesgo de confundirlo con
  una etiqueta real.
- `TagTrend` propio y no `MetricTrend`: aquí el veredicto es de dirección («Sube», «Baja») y tiene `NEW`; mezclarlo con
  `BETTER/WORSE` obligaría a la SPA a traducir dos veces.
- Destacados como listas de filas (repiten la fila del ranking): la SPA solo pinta y no tiene que cruzar ids.
- `errors` y `previousErrors` totales: el estado «Ningún error en este periodo» y su frase («En 1–10 nov apuntaste 19.»)
  necesitan los errores del tramo contados una vez, que no salen de sumar filas (una entrada con dos etiquetas suma dos).

### 3. Dominio (`domain/metrics`, sin Spring)

- `TagErrorCounts(byTag: Map<TagId, Int>, untagged: Int)`: lo que devuelve el puerto para un tramo.
- `TagTrend` (`UP`, `DOWN`, `SAME`, `NEW`) con `between(errors, previousErrors)`: `NEW` si `previous == 0`; `SAME` si
  `10 × |errors − previous| < previous` (aritmética entera, sin redondeos); si no, `UP` o `DOWN`. Es la regla del
  diseño aprobado (`Math.abs(a − b) < b × 0.1`).
- `TagErrors(tag: Tag?, errors: Int, previousErrors: Int?, trend: TagTrend?)`.
- `ErrorsByTag.of(period, comparisonPeriod, errors, previousErrors: Int?, current: TagErrorCounts, previous:
  TagErrorCounts?, tags: List<Tag>)`:
  - une las etiquetas de los dos tramos, descarta las eliminadas y las que no tienen errores en ninguno; sin
    comparación, solo las del periodo y `previousErrors`/`trend` a `null`;
  - ordena con `compareByDescending { errors }`, después `compareByDescending { errors − previous }` (solo con
    comparación), después `Tag.BY_NAME` con «Sin etiqueta» al final de su empate;
  - `mostErrors`: `take(3)` de las filas con etiqueta y `errors > 0`;
  - `mostImproved`: filas con etiqueta, `previous ≥ 3` y `10 × (previous − errors) > previous`, ordenadas por
    `previous − errors` descendente y `Tag.BY_NAME`, `take(3)`. Es la regla de la propuesta funcional («más del
    10 %»), así que una bajada de 10 a 9 da «Baja» pero no entra en «Lo que he mejorado».
  - Constantes con nombre: `HIGHLIGHTS = 3`, `MIN_PREVIOUS_FOR_IMPROVEMENT = 3`, `STABLE_PERCENT = 10`.

### 4. Aplicación

- Query `ports/input/queries/geterrorsbytag/`: `GetErrorsByTagQuery(period, comparisonPeriod, zone)`,
  `GetErrorsByTagUseCase` y `GetErrorsByTagHandler` (`@Transactional(readOnly = true)`):
  1. propietario de `CurrentOwner`;
  2. `countBetween` de los dos tramos (ya existe): da `errors` de cada tramo y, con `PeriodMetrics.of(...).hasData`,
     si hay datos de comparación. Así «sin datos de comparación» es exactamente el `previous == null` del resumen;
  3. `countErrorsByTag` del periodo y, solo con datos de comparación, del periodo de comparación;
  4. `TagRepository.findAllByIds` con los ids de los dos recuentos y `ErrorsByTag.of(...)`.
- Puerto `MetricsRepository.countErrorsByTag(ownerId, start, end): TagErrorCounts`, junto a `countBetween`.

### 5. Persistencia (`MetricsPostgresqlAdapter`, QueryDSL)

Dos consultas por tramo, filtradas por `ownerId`, `type = ERROR` y `occurredAt in [start, end)`:

1. Por etiqueta: `select tagId, count(entry) from EntryDb entry join entry.tagIds tagId` con `tagId in (select id from
   TagDb where ownerId = ? and deletedAt is null)`, `group by tagId`. La clave de `entry_tag` garantiza una fila por
   entrada y etiqueta, así que no hace falta `distinct`. Las etiquetas eliminadas se descartan ya en la consulta (y el
   dominio lo vuelve a comprobar con `isDeleted`).
2. Sin etiqueta: `count(entry)` con `entry.tagIds.isEmpty`, el mismo criterio que el de pendiente.

Con `countBetween` (tres consultas por tramo) y `findAllByIds`, unas 11 consultas por petición sobre índices
existentes, suficiente para un único usuario. Alternativa descartada: una sola consulta con `left join` y `coalesce`
para «Sin etiqueta», más difícil de leer con QueryDSL y sin ganancia apreciable.

### 6. Filtro «sin etiquetas» en `GET /api/entries`

- Parámetro `untagged` (`boolean`, opcional) y no `tagId=none` como en `classSession`: `tagId` es una lista de `uuid`
  generada como `List<UUID>`; admitir `none` obligaría a cambiarla a `List<String>` y a validar a mano. Con un booleano
  aparte el contrato existente no cambia.
- `EntryFilters.untagged: Boolean = false`; `EntryRestMapper.toFilters` lo recibe (`untagged == true`).
- En `EntryPostgresqlAdapter`, la condición de etiquetas pasa a ser `or` de `taggedWithAny(tagIds)` (si hay ids) y
  `ENTRY.tagIds.isEmpty` (si `untagged`): «Sin etiqueta» se comporta como una opción más de «Con cualquiera de ellas».
  El resto de filtros sigue combinándose con `and`.

### 7. API REST

- `MetricsController.getErrorsByTag`: mismos pasos que `getMetricsSummary` (reutiliza `dateRange(...)` y
  `regionZone`). `MetricsRestMapper` mapea `ErrorsByTag` a `ErrorsByTagDTO` (y `Tag` a `TagDTO`, como en el resumen de
  clase).
- `EntriesController.listEntries` recibe `untagged: Boolean?` (nuevo parámetro generado) y lo pasa al mapper.

## Risks / Trade-offs

- [Entradas cuyas etiquetas están todas eliminadas] → cuentan en `errors` (como en el resumen) pero en ninguna fila, así
  que la suma del ranking puede quedarse corta. Es coherente con Registros, que no deja filtrar por etiquetas
  eliminadas, y con el resumen de clase. Se documenta en la spec.
- [Etiqueta eliminada que «se ha dejado de fallar»] → no aparece en «Lo que he mejorado»; aceptable: el usuario la
  eliminó.
- [Conflictos con #70] → los dos changes añaden operaciones a `MetricsController`, `MetricsRepository`,
  `openapi-rest.yml` y `components.yml` de métricas. Si se trabajan a la vez, esta rama se apila sobre la de #70.
- [El veredicto de 10 → 9 es «Baja» y no entra en «Lo que he mejorado»] → es literal de la propuesta funcional (menos
  del 10 % es estable; mejora es más del 10 %) y del script del diseño; se fija con un test.
