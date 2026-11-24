## Context

- `main` ya tiene el alta (#28, con huella de idempotencia `Entry.fingerprintOf` y la columna `request_fingerprint`),
  la edición (#37, `EntryEdit` + `Entry.edit`, que solo cambia `updatedAt` si algo cambia de verdad), las etiquetas
  (#47) y la clase (#77). `EntryRestMapper` (MapStruct) traduce DTO ↔ comandos y `Entry` → `EntryDTO`.
- `EntryCounts.of(entries)` es hoy `EntryCounts(errors = entries.size, improvements = 0)`. Es el único sitio que
  decide los contadores: lo usan `ListClassSessionEntriesHandler` (entradas de una clase) y `ClassEntryStats`
  (resumen de #21 y listado de #24). Todos cargan las entradas como `Entry` del dominio, sin agregados SQL.
- El contrato de `ClassSessionEntries` ya expone `errorCount` e `improvementCount`, con la descripción «always 0
  until entries have a type».
- Precedente de enum persistido: `TagColor` en el dominio, `@Enumerated(EnumType.STRING)` y `VARCHAR(20)` en `TagDb`,
  `enum` en la spec OpenAPI.
- `GlobalExceptionHandler.handleHttpMessageNotReadable` ya convierte un `MismatchedInputException` (también el valor
  de enum desconocido) en `400 VALIDATION_ERROR` con el `field` del cuerpo.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato, del que depende reinalx/spa-lessoner#10, de forma compatible: quien no envía `type`
  registra errores como hasta ahora.
- Un único sitio para cada regla: el tipo por defecto (`Entry.register`), el cambio (`Entry.edit`) y los contadores
  (`EntryCounts.of`).
- Dejar el tipo en su columna, listo para el filtro de #57.

**Non-Goals:**
- Índice por tipo, filtros y métricas por tipo.

## Decisions

### 1. Contrato

En `v1/components/entries/components.yml`:

```yaml
EntryType:
  type: string
  description: >
    ERROR when what was said was wrong; IMPROVEMENT when it was correct but could sound more natural. Both have the
    same fields and rules.
  enum: [ERROR, IMPROVEMENT]
```

- `Entry.type`: `$ref EntryType`, en `required`.
- `RegisterEntryRequest.type`: `$ref EntryType`, opcional y `nullable`; ausente o `null` = `ERROR`. Se declara con
  `allOf: [$ref]` + `nullable: true` si el generador lo necesita para admitir `null`, igual que en el resto de la spec.
- `EditEntryRequest.type`: igual, ausente o `null` = conservar.
- `ClassSessionEntries.errorCount` / `improvementCount` (y los de `ClassSessionSummary` y `ClassSessionOverview`):
  descripción «Entries of type ERROR» / «Entries of type IMPROVEMENT», sin «until entries have a type».
- Descripciones de `registerEntry` y `editEntry` con el tipo. Sin códigos de error nuevos: el `400` de un valor
  desconocido sale del manejador existente.

Alternativa descartada: un booleano `improvement`. El enum deja sitio a otro tipo sin romper el contrato y se lee igual
en el filtro de #57.

### 2. Dominio

- `domain/entry/EntryType.kt`: `enum class EntryType { ERROR, IMPROVEMENT }`.
- `Entry` gana `val type: EntryType` (en el constructor privado, `register` y `restore`). `register(..., type:
  EntryType = EntryType.ERROR, ...)`: el valor por defecto está en el dominio, no en el controlador.
- `EntryEdit` gana `type: EntryType? = null` (`null` = conservar, como el resto de campos simples). `Entry.edit` lo
  aplica con `edit.type ?: type`; la comparación `edited == this` que ya decide `updatedAt` cubre el tipo.
- `EntryCounts.of(entries)`: `errors = count { it.type == ERROR }`, `improvements = count { it.type == IMPROVEMENT }`.
  `ClassEntryStats.pendingCount` no cambia: cuenta pendientes de los dos tipos.

### 3. Huella de idempotencia

`Entry.fingerprintOf(..., type)` añade la parte `"type:IMPROVEMENT"` solo cuando el tipo es `IMPROVEMENT`, con el
mismo patrón que `tagIdsPart` y `ClassSessionRequest.fingerprintPart` (partes opcionales con `listOfNotNull`). Así:

- sin `type` y con `ERROR` dan la misma huella (el mismo contenido, por la regla de la spec);
- las huellas ya guardadas de entradas anteriores siguen coincidiendo con sus reintentos, sin migrar
  `request_fingerprint`;
- repetir la clave con otro tipo cambia la huella → `IDEMPOTENCY_KEY_REUSED`.

Alternativa descartada: añadir siempre el tipo a la huella. Invalidaría los reintentos de las altas en vuelo durante
el despliegue y obligaría a recalcular las huellas guardadas.

### 4. Casos de uso

- `RegisterEntryCommand.type: EntryType = EntryType.ERROR`; `RegisterEntryHandler` lo pasa a `fingerprintOf` y a
  `Entry.register`. El replay no cambia (compara huellas).
- `EditEntryCommand.type: EntryType? = null`; `EditEntryHandler.toEdit` lo copia a `EntryEdit`. Cambiar el tipo no es
  un `ClassSessionChange`, así que no pasa por `lockOwner` ni por la regla de la clase en curso.
- `EntryRestMapper`: MapStruct mapea `EntryTypeDTO` ↔ `EntryType` por nombre; para el alta, `null` → `ERROR` con
  `defaultExpression` (como `tagIds`).

### 5. Persistencia

- Migración `V<AAAAMMDDHHmm>__add_type_to_entry.sql`:
  ```sql
  ALTER TABLE entry ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'ERROR'
      CONSTRAINT ck_entry_type CHECK (type IN ('ERROR', 'IMPROVEMENT'));
  ```
  El `DEFAULT` rellena las filas existentes (regla «las entradas que ya existían son errores») en una sola sentencia;
  se queda como red de seguridad, aunque la aplicación siempre escribe el valor.
- `EntryDb.type` con `@Enumerated(EnumType.STRING)` y `@Column(length = 20)`, como `TagDb.color`. `EntryMapper` lo
  copia en los dos sentidos (también el `@MappingTarget` de `update`).
- Sin índice: hoy ninguna consulta filtra por tipo. #57 decidirá si lo necesita junto con sus filtros.

## Risks / Trade-offs

- [El cambio de contrato rompe a la SPA si espera `type` antes de tenerlo] → `type` es obligatorio solo en la
  respuesta; la SPA de `main` ignora campos que no conoce y spa#10 sincroniza el contrato con `npm run api:sync`.
- [#54 (`GET /api/entries`) se mergea antes o después] → reutiliza `Entry`, así que trae `type` en cuanto los dos
  estén en `main`, sin tocar #54. Si se apilan, el orden da igual.
- [Huella condicional menos evidente] → test de `fingerprintOf` que fija que `ERROR` y ausente dan la misma huella y
  que una huella anterior a este cambio se sigue reconociendo (`EntriesIT`).

## Migration Plan

Migración aditiva con `DEFAULT`: se despliega con la aplicación. Rollback: la versión anterior ignora la columna (la
valida Hibernate solo para sus campos); si hiciera falta borrarla, `ALTER TABLE entry DROP COLUMN type` en una
migración nueva.
