## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#19)

- [ ] 1.1 Añadir `q` a `get` de `v1/services/entries/entries.yml` y `EntryHighlight`, `TagHighlight`, `TextRange` y
  `EntryPage.highlights` a `v1/components/entries/components.yml` (design.md §1); registrar los esquemas nuevos en
  `openapi-rest.yml`. Verificar que `./mvnw -pl api-rest -am generate-sources` genera `listEntries` con `q` y
  `EntryHighlightDTO`, y que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio (`domain/entry/search`)

- [ ] 2.1 `TextFold` con el mapa de índices al texto original y `TypoTolerance` (`maxErrors`, `osaWithin`) (design.md
  §4). Verificar con tests unitarios: «Gramática»→«gramatica», «ß»→«ss» con los índices correctos; `osaWithin`
  («recieve», «receive», 1), («freind», «friend», 1), («reseeve», «receive», 1) falso, («should», «could», 1) falso;
  `maxErrors` 0/1/2 en 4, 5, 7 y 8 letras.
- [ ] 2.2 `EntrySearch` y `TextRange` (design.md §2 y §4). Verificar con tests unitarios parametrizados con la tabla de
  casos de `specs/entries/spec.md` (coinciden y no coinciden) y los tramos: «expected» `6..14` con `EXPECTED`; palabra
  completa «expected» con `expectd`; «más» con `mas`; «Prepo» `0..5` en «Preposiciones»; vacío si las palabras están
  en campos distintos; normalización de espacios y `require` fuera de 2..100.

## 3. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 3.1 Migración `V<AAAAMMDDHHmm>__add_entry_search.sql` con las extensiones y las tres funciones, partiendo del
  prototipo de design.md §3. Verificar con `DatabaseMigrationIT` y con `EntrySearchSqlIT`, que llama a
  `lessoner_text_matches` con la tabla de casos de la spec, a `lessoner_typo_within` con los casos de 2.1 y a
  `lessoner_fold` con tildes y mayúsculas.
- [ ] 3.2 `searchedBy` en `listedBy` con las subconsultas de etiquetas y clase y `textMatches` (design.md §3); registrar
  la función con un `FunctionContributor` si hace falta. Verificar con `EntryRepositoryIT`: coincide por cada uno de los
  cinco sitios; una entrada que coincide en texto, dos etiquetas y clase sale una vez y cuenta una vez; la clase sin
  título no coincide; combinada con `pending` y con un filtro de #57; orden por fecha con coincidencias exactas y con
  errores mezcladas; páginas sin repeticiones; nada de otro propietario (entrada, etiqueta y clase); entradas borradas
  (#43) fuera; el SQL registrado usa subconsultas, no `join`, y el número de sentencias por página es el de #54.

## 4. Casos de uso (`application`)

- [ ] 4.1 `EntryFilters.search`, `ListedEntry`, `EntryHighlight`/`TagHighlight` y `ListEntriesHandler` (design.md §5).
  Verificar con tests MockK + Instancio: sin búsqueda, `highlight` nulo en todos; con búsqueda, tramos de los tres
  textos y solo de las etiquetas que coinciden; entrada que solo coincide por la clase con todo vacío; mismos
  `totalElements`, `totalPages`, `page` y `size` que `findPage`; los filtros llegan tal cual a `findPage`.

## 5. API REST (`api-rest`)

- [ ] 5.1 `EntriesController.listEntries` con `q` y `EntryRestMapper.toPageDto` con `highlights` (design.md §6).
  Verificar con tests de controlador: `q` normalizado llega al caso de uso; `highlights` en el orden de `items` y
  ausente sin `q`; `400 VALIDATION_ERROR` con el campo `q` con `a`, `  a  ` y 101 caracteres.

## 6. Integración (`boot`)

- [ ] 6.1 `EntrySearchIT` (`@IntegrationTest`) con los escenarios de `specs/entries/spec.md`, con entradas, etiquetas y
  clases creadas por la API (`POST /api/entries`, `PATCH`, `POST /api/class-sessions`): los cinco sitios, mayúsculas y
  tildes, tolerancia y sus límites, sin duplicados, combinada con `pending`, orden, sin coincidencias, propietario,
  tramos exactos, con error, con tildes, en etiquetas y vacíos si solo coincide la clase, y `400`/`401`. Verificar que
  pasa en verde.
- [ ] 6.2 `EntrySearchConsistencyIT` (design.md §7): misma tabla con `lessoner_text_matches` y con `EntrySearch`.
  Verificar que discrepar en un caso hace fallar el test (probándolo una vez cambiando un umbral en local).

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#60 actualizado, incluidos «Los datos se filtran siempre por el propietario autenticado» y
  «Migraciones Flyway incluidas». En la PR, la nota de por qué distancia de edición y no trigramas (design.md §2).
