## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#10)

- [x] 1.1 Añadir `EntryType` a `v1/components/entries/components.yml`, `type` obligatorio en `Entry` y opcional y
  nullable en `RegisterEntryRequest` y `EditEntryRequest` (design.md §1); actualizar las descripciones de
  `registerEntry`, `editEntry`, `errorCount` e `improvementCount` (sin «until entries have a type»). Verificar que
  `./mvnw -pl api-rest -am generate-sources` genera `EntryTypeDTO` y los campos `type`, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio

- [x] 2.1 `EntryType` y `Entry.type` en `register` (por defecto `ERROR`), `restore` y el constructor (design.md §2).
  Verificar con tests: sin tipo registra `ERROR`; con `IMPROVEMENT` registra mejora; `isPending` igual para los dos.
- [x] 2.2 `EntryEdit.type` y su aplicación en `Entry.edit`. Verificar con tests: cambia el tipo y actualiza
  `updatedAt`; mismo tipo o `null` → misma entrada y mismo `updatedAt`; el resto de campos, la clase y las fechas no
  cambian.
- [x] 2.3 `Entry.fingerprintOf` con la parte del tipo solo para `IMPROVEMENT` (design.md §3). Verificar con tests:
  `ERROR` y la huella sin tipo son iguales; `IMPROVEMENT` da otra huella; la huella de un contenido sin tipo es la
  misma que antes del cambio (valor fijado en el test).
- [x] 2.4 `EntryCounts.of` por tipo. Verificar con tests de `EntryCounts` y `ClassEntryStats` (errores, mejoras y
  pendientes de los dos tipos).

## 3. Casos de uso (`application`)

- [x] 3.1 `RegisterEntryCommand.type` y `RegisterEntryHandler` (huella y alta con el tipo). Verificar con tests MockK +
  Instancio: registra el tipo pedido; sin tipo, `ERROR`; replay con mismo tipo → misma entrada; con otro tipo →
  `IDEMPOTENCY_KEY_REUSED` sin insertar.
- [x] 3.2 `EditEntryCommand.type` y `EditEntryHandler.toEdit`. Verificar con tests: `type` llega a `EntryEdit`; un
  cambio solo de tipo hace `update` sin `lockOwner` ni consultar la clase en curso; `null` no cambia nada.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 Migración `V<AAAAMMDDHHmm>__add_type_to_entry.sql` (columna, `DEFAULT 'ERROR'` y `CHECK`, design.md §5),
  `EntryDb.type` y `EntryMapper` en los dos sentidos. Verificar con `DatabaseMigrationIT` y `EntryRepositoryIT`:
  una fila insertada sin `type` por SQL se lee como `ERROR`; `insertIfAbsent` y `update` guardan y leen
  `IMPROVEMENT`.

## 5. API REST (`api-rest`)

- [x] 5.1 `EntryRestMapper`: `type` del alta (`null` → `ERROR`) y de la edición (`null` → conservar) y `Entry.type` en
  `EntryDTO`. Verificar con `EntriesControllerTest` (`@WebMvcTest`): el comando lleva el tipo; la respuesta trae
  `type`; `type` `TYPO` → `400 VALIDATION_ERROR` con `field` `type` en `POST` y en `PATCH`.

## 6. Tests de integración (`boot`)

- [x] 6.1 Casos en `EntriesIT`, uno por escenario de `specs/entries/spec.md`: registrar una mejora (ejemplo de la
  historia), sin tipo es error, tipo desconocido, mejora sin forma mejorada, mejora pendiente, reintento con el mismo
  tipo, misma clave con otro tipo (`409`), error explícito o implícito, de error a mejora, mismo tipo sin `updatedAt`
  nuevo, editar otro campo conserva el tipo, cambiar el tipo con una clase en curso y la entrada sigue en ella.
- [x] 6.2 Casos en `ClassSessionEntriesIT`, `ClassSessionSummaryIT` y `ClassSessionListIT` para los escenarios de
  `specs/class-sessions/spec.md`: errores y mejoras, cambio de tipo que mueve los contadores, resumen con una mejora
  pendiente y listado con una mejora.

## 7. Cierre

- [x] 7.1 `./mvnw verify` en verde (Spotless, ktlint y JaCoCo incluidos), datos siempre filtrados por el propietario
  autenticado (sin consultas nuevas) y checklist de la definición de hecho de reinalx/mic-lessoner#31 marcado.
