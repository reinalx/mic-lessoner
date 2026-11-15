## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#15)

- [x] 1.1 Crear `v1/components/tags/components.yml` (`TagColor`, `Tag`, `TagNotFoundProblem`) y
  `v1/services/tags/tags.yml` con `GET` (`listTags`), y registrar el tag `tags`, el path `/tags` y los esquemas en
  `openapi-rest.yml` (design.md §1). Verificar que `./mvnw -pl api-rest -am generate-sources` genera
  `TagsApi.listTags(): ResponseEntity<List<TagDTO>>` y el `enum` de colores.
- [x] 1.2 Añadir `tagIds` a `RegisterEntryRequest` y a `EditEntryRequest`, `tags` (obligatorio) y la nueva descripción
  de `pending` a `Entry`, el `404` `TagNotFoundProblem` a `POST /api/entries` y la descripción de los dos códigos al
  `404` de `PATCH /api/entries/{id}` (design.md §1). Verificar que los DTO generados tienen `tagIds: List<UUID>?` y
  `tags: List<TagDTO>`, y que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio

- [x] 2.1 `domain/tag`: `TagId`, `TagName` (con su `DomainGenerator` en `DomainInstancioServiceProvider`), `TagColor`
  en el orden de la paleta, `Tag` con `Tag.create(ownerId, name, color, now)` y el comparador por nombre (`Collator`
  `es`, fuerza primaria, y después `id`). Verificar con tests: recorte, vacío y más de 40 caracteres rechazados;
  «árbol» y «Arbol» empatan por nombre y se ordenan por `id`.
- [x] 2.2 `InitialTagCatalog` y `TagUsage` + `TagRanking.byUsage` (design.md §3 y §4). Verificar con tests: los 12
  nombres del criterio, 12 colores distintos y la asignación de design.md §2; orden por uso descendente, empate
  alfabético con tildes y mayúsculas, y todo a cero en orden alfabético.
- [x] 2.3 `Entry` con `tagIds` (`register`, `isPending`, `registrationFingerprint()`) y `EntryEdit.tagIds` en
  `Entry.edit` (design.md §5). Verificar con tests: pendiente sin explicación, sin etiquetas y sin nada, y no pendiente
  con las dos; huella igual con las etiquetas en otro orden, distinta con otras etiquetas e idéntica a la de #28 sin
  etiquetas; `edit` con `null` conserva, vacío quita, lista sustituye, y el mismo conjunto no mueve `updatedAt`.
- [x] 2.4 `TAG_NOT_FOUND(404)` en `ErrorCode`. Verificar con `ErrorCodeTest`.

## 3. Casos de uso (`application`)

- [x] 3.1 Puerto `ports/output/tag/TagRepository` (`claimInitialCatalog`, `saveAll`, `findAllByIds`, `findUsages`),
  `readmodels/entry/TaggedEntry` y el componente `TaggedEntries` (carga de etiquetas en una consulta, orden por nombre y
  `TAG_NOT_FOUND` con `details.tagIds`). Verificar con tests MockK + Instancio: una sola llamada a `findAllByIds` para
  varias entradas; ids que faltan → excepción con exactamente esos ids; el módulo compila sin dependencias web.
- [x] 3.2 Comando `SeedInitialTagCatalog` (`ports/input/commands/seedtagcatalog`, transaccional, con `Clock`). Verificar
  con tests: si `claimInitialCatalog` devuelve `true`, guarda las 12 etiquetas del propietario con la fecha del reloj;
  si devuelve `false`, no guarda nada.
- [x] 3.3 Consulta `ListTags` (`ports/input/queries/listtags`, con `CurrentOwner`). Verificar con tests: devuelve las
  etiquetas en el orden de `TagRanking`; sin sesión, el `UNAUTHENTICATED` de `CurrentOwner` se propaga sin tocar el
  repositorio.
- [x] 3.4 `RegisterEntryHandler` y `EditEntryHandler` con etiquetas (design.md §5): validan antes de escribir y
  devuelven `TaggedEntry`. Verificar con tests: alta con etiquetas válidas, `TAG_NOT_FOUND` sin `insertIfAbsent`,
  reintento que devuelve las etiquetas de la entrada guardada; edición con `ENTRY_NOT_FOUND` antes que
  `TAG_NOT_FOUND`, `TAG_NOT_FOUND` sin `update` y `tagIds` `null` sin consultar etiquetas.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 Migración `V<AAAAMMDDHHmm>__create_tag.sql` (design.md §6), posterior a la de `entry`. Verificar con
  `DatabaseMigrationIT` y Hibernate en `validate`.
- [x] 4.2 `TagDb`, `TagMapper`, métodos nuevos de `ValueObjectMapper`, `TagJpaRepository` (marca nativa con
  `ON CONFLICT DO NOTHING` y consulta de uso con `LEFT JOIN` y `GROUP BY`) y `TagPostgresqlAdapter`. Verificar con
  `TagRepositoryIT` en `boot`: `claimInitialCatalog` devuelve `true` la primera vez y `false` después, también con dos
  hilos a la vez; `findUsages` cuenta por propietario e incluye las de uso `0`; `findAllByIds` no devuelve etiquetas de
  otro propietario; el índice rechaza «gramática» si ya existe «Gramática» para el mismo propietario.
- [x] 4.3 `EntryDb.tagIds` sobre `entry_tag`, y `insertIfAbsent`, `findByIdempotencyKey`, `findForUpdate` y `update`
  con las etiquetas. Verificar con `EntryRepositoryIT`: inserta las filas de `entry_tag` solo si inserta la entrada;
  lee el conjunto; `update` sustituye el conjunto y deja igual el resto de columnas que ya probaba #37.
  «QueryDSL para búsquedas» no aplica: no hay búsquedas con filtros.

## 5. API REST (`api-rest`)

- [x] 5.1 `TagsController` y `TagRestMapper`. Verificar con `TagsControllerTest` (`@WebMvcTest`): `200` con la lista en
  el orden del caso de uso y `color` como clave.
- [x] 5.2 `EntryRestMapper` y `EntriesController` con `tagIds` y `tags` (de `TaggedEntry`). Verificar con
  `EntriesControllerTest`: `tagIds` ausente → comando sin etiquetas en el alta y `null` en la edición; `tags` en el
  `201`, el `200` del reintento y el `200` del `PATCH`; `404` con `code` `TAG_NOT_FOUND` y `details.tagIds`.

## 6. Arranque y tests de integración (`boot`)

- [x] 6.1 `ApplicationRunner` que lanza `SeedInitialTagCatalog` con `AuthProperties.ownerId` (design.md §3). Verificar
  con un test que, al arrancar el contexto de `@IntegrationTest`, `TestAuth.OWNER_ID` tiene las 12 etiquetas, y que
  volver a lanzar el comando no añade ninguna.
- [x] 6.2 `TagsIT` (`@IntegrationTest`, borrando antes de cada caso las entradas del propietario de prueba). Verificar
  cada escenario de `specs/tags/spec.md`: catálogo y colores, orden alfabético sin entradas, las más usadas primero y
  el cambio de orden, etiqueta de otro propietario (insertada por SQL) que no aparece, y `401` sin sesión.
- [x] 6.3 Casos de etiquetas en `EntriesIT`. Verificar cada escenario de `specs/entries/spec.md`: alta con dos, sin,
  repetidas, de otro propietario y que no existen (`404` y ninguna fila nueva); orden de `tags`; `pending` en el alta y
  al editar (completar explicación con y sin etiquetas, completar y quitar etiquetas); edición que sustituye, quita,
  conserva y reenvía en otro orden sin mover `updatedAt`; `TAG_NOT_FOUND` al editar sin cambiar nada; reintento con
  las etiquetas en otro orden (`200`) y con otras (`409`).
- [x] 6.4 Si `ListClassSessionEntries` de #18 ya está en la rama base, que sus entradas lleven `tags` usando
  `TaggedEntries`. Verificar con un caso en su IT de una entrada con etiquetas. Si #18 aún no está, anotarlo en la PR
  para que lo haga #18.

## 7. Cierre

- [x] 7.1 `./mvnw verify` en verde (Spotless, ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#47 actualizado. Comprobar que todas las consultas nuevas filtran por el propietario autenticado
  (o por el configurado, en el arranque).
