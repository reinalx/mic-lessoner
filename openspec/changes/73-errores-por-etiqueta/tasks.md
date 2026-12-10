## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#23)

- [x] 1.1 Rama desde `main` o, si la de #70 sigue abierta, apilada sobre ella (tocan los mismos ficheros de métricas).
- [x] 1.2 En `v1/components/metrics/components.yml`, `ErrorsByTag`, `TagErrors` y `TagTrend` (design.md §2), con
  descripciones en inglés de qué cuenta cada campo, `minimum: 0` en los contadores, `maxItems: 3` en los destacados y
  los anulables con `allOf` + `nullable: true`; `tag` reutiliza `Tag` de `tags/components.yml`.
- [x] 1.3 `v1/services/metrics/metrics-errors-by-tag.yml` con `GET` (`tags: [metrics]`, `operationId: getErrorsByTag`),
  los cinco parámetros obligatorios como en `metrics-summary.yml` y las respuestas `200`, `400`, `401` y `500`.
  Registrar en `openapi-rest.yml` el path `/metrics/errors-by-tag` y los esquemas.
- [x] 1.4 Parámetro `untagged` (`boolean`, opcional) en `v1/services/entries/entries.yml`, con la descripción de que se
  combina con `tagId` como «cualquiera de ellas».
- [x] 1.5 Verificar que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores y que
  `./mvnw -pl api-rest -am generate-sources` genera `getErrorsByTag` en `MetricsApi`, `ErrorsByTagDTO`, `TagTrendDTO` y
  `untagged: Boolean?` en `listEntries`.

## 2. Dominio (`domain/metrics`)

- [x] 2.1 `TagErrorCounts` y `TagTrend.between(errors, previous)`. Verificar con tests: 5 frente a 4 → `UP`; 20 frente
  a 21 → `SAME`; 9 frente a 10 → `DOWN`; 11 frente a 10 → `UP`; 2 frente a 0 → `NEW`; 0 frente a 3 → `DOWN`.
- [x] 2.2 `TagErrors` y `ErrorsByTag.of(...)` (design.md §3). Verificar con tests (Instancio para las `Tag`) los
  escenarios de la spec: ranking con empates (más errores, después la que más sube, después nombre, «Sin etiqueta» al
  final del empate); etiquetas a 0 al final con `DOWN`; sin errores en ninguno de los dos tramos no aparecen; etiquetas
  eliminadas descartadas; `mostErrors` sin «Sin etiqueta» y con menos de 3; `mostImproved` con el mínimo de 3 antes, la
  bajada de más del 10 % (10 → 9 fuera), orden por bajada y nombre e incluyendo las que llegan a 0; sin comparación →
  `previousErrors` y `trend` `null`, solo etiquetas con errores ahora y `mostImproved` vacío; periodo sin errores.

## 3. Caso de uso (`application`)

- [ ] 3.1 Puerto `MetricsRepository.countErrorsByTag(ownerId, start, end): TagErrorCounts`.
- [ ] 3.2 `GetErrorsByTagQuery`, `GetErrorsByTagUseCase` y `GetErrorsByTagHandler` (design.md §4). Verificar con tests
  MockK + Instancio: usa el propietario de `CurrentOwner` y los instantes de cada tramo en la zona de la query; con
  comparación sin datos (`countBetween` todo a 0) no pide `countErrorsByTag` del tramo de comparación y devuelve
  `previousErrors` `null`; pide a `TagRepository` los ids de los dos recuentos.
- [ ] 3.3 `EntryFilters.untagged` (por defecto `false`). Verificar que los tests de `ListEntriesHandler` siguen en verde.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 4.1 `MetricsPostgresqlAdapter.countErrorsByTag` con las dos consultas de design.md §5. Verificar en
  `boot/.../persistence/MetricsRepositoryIT`: cuenta por etiqueta los errores en `[start, end)` (bordes incluidos y
  excluidos); una entrada con dos etiquetas cuenta en las dos; ignora mejoras, entradas eliminadas, etiquetas
  eliminadas y datos de otro propietario; `untagged` cuenta solo los errores sin ninguna etiqueta (no los que solo
  tienen etiquetas eliminadas).
- [ ] 4.2 Condición `untagged` en `EntryPostgresqlAdapter` (design.md §6). Verificar en `EntryRepositoryIT`: solo sin
  etiquetas; sin etiquetas o con una de las pedidas, cada entrada una vez; combinado con periodo y tipo; las que solo
  tienen etiquetas eliminadas no salen. Sin migraciones.

## 5. API REST (`api-rest`)

- [ ] 5.1 `MetricsController.getErrorsByTag` y `MetricsRestMapper` (design.md §7). Verificar con `MetricsControllerTest`:
  `200` con el JSON (`tag` `null` para «Sin etiqueta», `previousErrors` y `trend` `null` sin comparación, enums
  `UP`/`DOWN`/`SAME`/`NEW`); `400` con el campo `to`, `compareTo` o `timeZone` sin llamar al caso de uso.
- [ ] 5.2 `EntriesController.listEntries` con `untagged` hasta `EntryFilters`. Verificar con el test del controlador:
  `untagged=true` llega como `true` y la ausencia como `false`.

## 6. Integración (`boot`)

- [ ] 6.1 `boot/.../metrics/ErrorsByTagIT` (`@IntegrationTest`) con los escenarios de la spec de `metrics`: ranking,
  veredictos y destacados con los datos del diseño (1–10 dic frente a 1–10 nov); «Sin etiqueta»; varias etiquetas;
  `errors` igual que `current.errors` del resumen; comparación vacía; periodo sin errores; límites del día en
  `Europe/Madrid`; parámetros no válidos → `400 VALIDATION_ERROR`; sin sesión → `401`; otro propietario fuera.
- [ ] 6.2 En `boot/.../entries/EntryFiltersIT`, los escenarios nuevos de «Filtrar el listado por etiquetas»
  (`untagged` solo, con `tagId`, con periodo y tipo, con etiquetas eliminadas, valor no booleano → `400`).

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (Spotless/ktlint y cobertura JaCoCo incluidos) y checklist de la definición de hecho
  de #73 marcado («Migraciones Flyway» no aplica).
