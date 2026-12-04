## 1. Contrato de API (primer commit tras el change)

- [ ] 1.1 Quitar `TagColor`, la propiedad `color` y su `required` de `Tag` en `v1/components/tags/components.yml`, y la
  referencia `TagColor` de `openapi-rest.yml`. Verificar que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores y que
  `./mvnw -pl api-rest -am generate-sources` ya no genera el color en los DTO.

## 2. Dominio y aplicación

- [ ] 2.1 Borrar `TagColor.kt`; quitar `color` de `Tag` y dejar `create(ownerId, name, now)` como única factoría;
  `InitialTagCatalog` como lista de nombres. Verificar con `InitialTagCatalogTest` (los 12 nombres; se borran los
  tests de color).
- [ ] 2.2 Quitar el color de los tests de `domain` y `application` que construyen etiquetas. Verificar con
  `./mvnw -pl application -am test`.

## 3. Persistencia

- [ ] 3.1 Migración `V<fecha>__drop_tag_color.sql` (design.md §2) y quitar `color` de `TagDb` y `TagMapper`. Verificar
  con `TagRepositoryIT` y `EntryRepositoryIT` sobre Testcontainers, con todas las migraciones aplicadas.

## 4. API REST e integración

- [ ] 4.1 Actualizar `TagsControllerTest`, `EntriesControllerTest` y `ClassSessionsControllerTest`. Verificar que las
  respuestas de etiquetas, entradas y resumen no traen `color`.
- [ ] 4.2 Actualizar `TagsIT`, `EntriesIT` y `ClassSessionSummaryIT`. Verificar en `TagsIT` el escenario «Sin color».

## 5. Cierre

- [ ] 5.1 En `openspec/specs/tags/spec.md`, quitar del `Purpose` «el color que distingue a cada etiqueta» (el delta no
  cambia el `Purpose`). Verificar con `openspec validate --specs`.
- [ ] 5.2 Verificar que `git grep -n -i -w -e TagColor -e color -- apis ':(glob)**/src/**'` solo devuelve las
  migraciones (la original y la que borra la columna) y las comprobaciones de que `color` no viene.
- [ ] 5.3 `./mvnw verify` en verde (Spotless y cobertura JaCoCo incluidos).
- [ ] 5.4 Indicar en la PR que cambia el contrato de endpoints que usa la SPA y qué tiene que ajustar al sincronizarlo.
