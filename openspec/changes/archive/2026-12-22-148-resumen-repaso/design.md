## Context

Ver proposal.md (Why). Lo que ya existe y condiciona el diseño (leído en `origin/main`):

- `Entry` (dominio `entry`) con `createdAt`; las eliminadas se marcan con `deleted_at` y `EntryDb` las deja fuera con
  `@SQLRestriction("deleted_at is null")`. `EntryRepository.purgeDeletedExcept` borra de verdad las eliminadas
  anteriores a la última (solo se puede deshacer la última eliminación).
- `ClassSession` con `startedAt`/`endedAt` (`isActive` = sin `endedAt`) y `ClassSessionRepository.findActive`; índice
  parcial único de clase en curso por propietario.
- Métricas ya resuelven «hoy» y los días con la zona IANA que manda la SPA: parámetro `timeZone` obligatorio validado
  con `regionZone(timeZone)` (`api-rest/parameters/RegionZone.kt`), que lanza `InvalidRequestParameterException` y
  acaba en `400 VALIDATION_ERROR` con el campo.
- Los handlers reciben `Clock` (bean de `boot/config/ClockConfig`, precisión de microsegundos) y `CurrentOwner`.
- Lecturas con QueryDSL sobre las entidades `*Db` (`MetricsPostgresqlAdapter`), migraciones Flyway
  `V<AAAAMMDDHHmm>__<descripcion>.sql` en `lessoner-postgresql`.
- No existe nada de repasos. La #151 (hacer el test) creará el agregado `PracticeTest` con sus preguntas y las
  respuestas, y será quien cree y actualice los `ReviewItem` (creación perezosa, en la primera respuesta).

## Goals / Non-Goals

**Goals:**
- Un único endpoint con todo lo que pinta la tarjeta de repaso y el punto de la navegación, con las reglas («toca
  repasar», siguiente repaso, plazos) en el dominio y sus tests.
- Fijar ya el modelo de repaso que usará la #151 (nivel, dominada, último y próximo repaso) y la parte del repaso en
  curso que necesita el resumen, sin implementar el repaso.
- Que el resumen funcione igual antes y después de la #151: sin estados de repaso, todas las entradas son nuevas.

**Non-Goals:**
- Escribir estados de repaso o repasos (no hay comandos en esta subtarea).
- Desglose por niveles, historial o «se me resisten» (#155).
- Optimizar más allá del volumen de un único usuario.

## Decisions

### 1. Endpoint propio en un recurso nuevo `practice`

`GET /api/practice/summary?timeZone=<zona>`, `tags: [practice]`, `operationId: getPracticeSummary`,
`security: sessionCookie` (por defecto). Respuestas `200 PracticeSummary`, `400 BadRequest`, `401 Unauthorized`,
`500 InternalServerError`. Genera la interfaz `PracticeApi`.

- Recurso `practice` y no `tests`: «test» choca con el vocabulario de pruebas del código y la #151 colgará de aquí
  (`/api/practice/tests`, `/api/practice/tests/{id}/answers`…).
- Solo `timeZone`, no la fecha: el servidor calcula «hoy» con su reloj en la zona del dispositivo, como Métricas.
  Mandar también la fecha solo serviría si el reloj del móvil va mal, y abriría peticiones con fechas inventadas.
- Un endpoint para la pantalla y para el punto de la navegación: la SPA lo pide desde el layout y lo reutiliza en
  Tests; no merece la pena otro endpoint solo con `reminder`.

### 2. Contrato

```yaml
PracticeSummary:                       # todos required
  totalEntries:                     int32 ≥ 0
  dueEntries:                       int32 ≥ 0   # newEntries + recallEntries
  newEntries:                       int32 ≥ 0
  recallEntries:                    int32 ≥ 0
  masteredEntries:                  int32 ≥ 0
  finishedClassesSinceLastPractice: int32 ≥ 0
  reminder:                         boolean
  nextReview:                       NextReview | null
  inProgressTest:                   PracticeTestProgress | null

NextReview:                            # todos required
  date:    date                         # día de calendario en timeZone
  entries: int32 ≥ 1

PracticeTestProgress:                  # todos required
  id:        uuid
  answered:  int32 ≥ 0
  questions: int32 ≥ 1
```

- Los anulables con `$ref` van con `allOf: [$ref] + nullable: true`, como el resto del contrato (OpenAPI 3.0.3).
- `dueEntries` y `recallEntries` aunque se deduzcan: la SPA no repite la regla y la #152 («cuántas me quedan») usará las
  mismas cifras.
- `finishedClassesSinceLastPractice` además de `reminder`: el diseño dice «Llevas 2 clases sin repasar» con la cifra
  real.
- `reminder` ya tiene en cuenta la clase en curso: la regla completa vive en un sitio. La SPA refresca el resumen al
  empezar o terminar una clase (reinalx/spa-lessoner#96).
- `PracticeTestProgress.id` para que la #149 abra el repaso a medias sin otra consulta.
- No se expone el máximo de 20 preguntas ni los plazos: son texto fijo en la SPA y regla de la #151.

### 3. Dominio `practice`

Paquete nuevo `domain/practice`, separado de `entry`:

- `ReviewLevel(value: Int)`: value object 1–5 con `interval` (1, 3, 7, 14 y 30 días) y su `DomainGenerator` para
  Instancio. `ReviewLevel.FIRST` y `ReviewLevel.LAST` para la #151.
- `MemoryState(level, mastered, reviewedAt, dueAt)` con la factoría `MemoryState.reviewed(level, mastered, at)`, que
  calcula `dueAt = at + plazo` (60 días si está dominada, `MASTERED_INTERVAL`). `isDue(endOfToday) = dueAt <
  endOfToday`. Los contadores que solo necesita el repaso (fallos seguidos escribiendo, aciertos para volver a escribir)
  los añade la #151 a este value object.
- `ReviewItem(entryId: EntryId, ownerId: OwnerId, memory: MemoryState)`: agregado con el `EntryId` como identidad, con
  `restore(...)` para el adaptador. Una entrada sin `ReviewItem` es nueva.
- `PracticeTestId` (UUID) y `PracticeTestProgress(id, answered, questions)` con `answered in 0..questions`.
- `ReviewCounts(total, new, recall, mastered)` con `due = new + recall` e `isUpToDate = total > 0 && due == 0`.
- `NextReview(date: LocalDate, entries: Int)`.
- `PracticeSummary.of(counts, finishedClassesSinceLastPractice, classInProgress, nextReview, inProgressTest)`:
  `reminder = finishedClasses >= REMINDER_CLASSES (2) && counts.due > 0 && !classInProgress`; `nextReview` solo si
  `counts.isUpToDate`. `PracticeSummary.practiceSince(lastAnsweredAt, firstEntryAt) = lastAnsweredAt ?: firstEntryAt`.

Alternativa descartada: guardar el estado de repaso dentro de `Entry`. Mezcla dos ciclos de vida (editar una entrada
no es repasarla) y obliga a tocar el agregado más usado; además la fase 3 podrá cambiar Leitner por FSRS dentro de
`MemoryState` sin tocar las entradas.

### 4. «Le toca hoy» con un instante y la zona de la petición

Se guarda `due_at` como instante (`reviewed_at + N × 24 h`) y una entrada está para repasar si `due_at <
inicio de mañana en timeZone`, es decir, si el día de `due_at` en la zona del dispositivo es hoy o anterior. El
handler calcula `endOfToday = LocalDate.now(clock.withZone(zone)).plusDays(1).atStartOfDay(zone).toInstant()`.

- Alternativa descartada: guardar la fecha de repaso (`LocalDate`). Obligaría a la #151 a conocer la zona al responder
  y fallaría si el usuario cambia de zona.
- Alternativa descartada: calcular el plazo en la consulta a partir del nivel. Complica las consultas y el índice, y
  ata el modelo a Leitner.
- Lo atrasado sigue contando sin hacer nada: la condición es «antes de mañana», no «hoy».

### 5. Persistencia

Dos migraciones (con la marca de tiempo del día en que se implementen, posterior a la última de `main`):

```sql
-- V<…>__create_review_item.sql
CREATE TABLE review_item (
    entry_id    UUID        PRIMARY KEY REFERENCES entry (id) ON DELETE CASCADE,
    owner_id    UUID        NOT NULL,
    level       SMALLINT    NOT NULL,
    mastered    BOOLEAN     NOT NULL,
    reviewed_at TIMESTAMPTZ NOT NULL,
    due_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_review_item_level CHECK (level BETWEEN 1 AND 5),
    CONSTRAINT ck_review_item_due_after_reviewed CHECK (due_at > reviewed_at)
);
CREATE INDEX ix_review_item_owner_due_at ON review_item (owner_id, due_at);

-- V<…>__create_practice_test.sql
CREATE TABLE practice_test (
    id               UUID        PRIMARY KEY,
    owner_id         UUID        NOT NULL,
    started_at       TIMESTAMPTZ NOT NULL,
    questions        SMALLINT    NOT NULL,
    answered         SMALLINT    NOT NULL,
    last_answered_at TIMESTAMPTZ,
    ended_at         TIMESTAMPTZ,
    CONSTRAINT ck_practice_test_questions CHECK (questions BETWEEN 1 AND 20),
    CONSTRAINT ck_practice_test_answered CHECK (answered BETWEEN 0 AND questions),
    CONSTRAINT ck_practice_test_ended_after_started CHECK (ended_at IS NULL OR ended_at >= started_at)
);
CREATE UNIQUE INDEX ux_practice_test_in_progress_owner ON practice_test (owner_id) WHERE ended_at IS NULL;
CREATE INDEX ix_practice_test_owner_last_answered_at ON practice_test (owner_id, last_answered_at);
```

- `review_item` cuelga de `entry` con `ON DELETE CASCADE`: al purgar una eliminada desaparece su estado; mientras la
  eliminación se puede deshacer, el estado se conserva y vuelve a contar al restaurarla. `owner_id` se repite para
  filtrar siempre por propietario y para el índice.
- Dominada = `mastered` con `level` 5: la #151 sabe de qué nivel viene si falla una dominada.
- `practice_test` tiene solo lo que lee el resumen. `answered` y `last_answered_at` los mantiene la #151 en el mismo
  agregado al responder; esa subtarea añade las preguntas, las respuestas y cómo terminó (terminado o abandonado). Una
  fila con `ended_at` nulo es el repaso a medias, y el índice único garantiza que solo hay uno por propietario.
- Entidades `ReviewItemDb` y `PracticeTestDb` (solo lectura en esta subtarea) y mappers MapStruct a `ReviewItem` y
  `PracticeTestProgress`.

### 6. Puertos y consultas

Puerto nuevo `application/ports/output/practice/PracticeRepository`:

- `countReviews(ownerId, endOfToday): ReviewCounts`: una consulta QueryDSL sobre `EntryDb` (las eliminadas ya quedan
  fuera) con `leftJoin(REVIEW_ITEM).on(REVIEW_ITEM.entryId.eq(ENTRY.id))`, filtrada por `ENTRY.ownerId`, con
  `count(*)`, `count(case when REVIEW_ITEM.entryId is null)`, `count(case when REVIEW_ITEM.dueAt < endOfToday)` y
  `count(case when REVIEW_ITEM.mastered)`.
- `nextReview(ownerId, endOfToday, zone): NextReview?`: el mínimo `due_at >= endOfToday` de las entradas vivas da el
  día `D` en la zona; después se cuentan las de `[inicio de D, inicio de D + 1)`.
- `findTestInProgress(ownerId): PracticeTestProgress?` (`ended_at is null`).
- `lastAnsweredAt(ownerId): Instant?` (`max(last_answered_at)` de todos sus repasos, terminados, abandonados o a medias).
- `firstEntryAt(ownerId): Instant?` (`min(created_at)` de sus entradas vivas).

En `ClassSessionRepository`, `countFinishedEndedAfter(ownerId, since): Long` (`ended_at > since`). Una clase en la que
se respondió algo y que termina después cuenta: «terminada desde el último repaso».

### 7. Caso de uso `GetPracticeSummary`

`application/ports/input/queries/getpracticesummary/`: `GetPracticeSummaryQuery(zone: ZoneId)`,
`GetPracticeSummaryUseCase` y `GetPracticeSummaryHandler` (`@Transactional(readOnly = true)`), con `PracticeRepository`,
`ClassSessionRepository`, `CurrentOwner` y `Clock`:

1. `endOfToday` con el reloj y la zona (decisión 4).
2. `counts = countReviews(...)`; `nextReview` solo si `counts.isUpToDate`.
3. `since = PracticeSummary.practiceSince(lastAnsweredAt, firstEntryAt)`; clases = `since?.let {
   countFinishedEndedAfter(...) } ?: 0`.
4. `classInProgress = findActive(owner) != null`; `inProgressTest = findTestInProgress(owner)`.
5. `PracticeSummary.of(...)`.

### 8. API REST

`PracticeController` implementa `PracticeApi`: `regionZone(timeZone)`, ejecuta el caso de uso y mapea con
`PracticeRestMapper` a `PracticeSummaryDTO`. Sin `timeZone` o con una zona no válida, `400 VALIDATION_ERROR` con el
campo sin llamar al caso de uso, como `MetricsController`.

## Risks / Trade-offs

- [La tabla `practice_test` se adelanta a la #151] → Solo las columnas que lee el resumen; la #151 añade las suyas y,
  si su diseño lo pide, puede derivar `answered` y `last_answered_at` de las respuestas cambiando solo este adaptador.
- [Si esta historia llega a producción antes que la #149, «Empezar repaso» no lleva a ningún sitio y, tras 2 clases,
  aparece el aviso] → Desplegar juntas #146 y #149, o no mergear la `[FE]` hasta que la #149 esté lista.
- [`due_at = reviewed_at + N × 24 h` ignora los cambios de hora] → El desfase es de una hora y solo cambia el día si el
  repaso fue a menos de una hora de la medianoche el día del cambio. Aceptable.
- [«Hoy» sale del reloj del servidor con la zona del móvil] → Si el reloj del móvil va mal, el día puede no coincidir
  con el que ve el usuario. Mismo criterio que Métricas.

## Migration Plan

Dos migraciones nuevas, sin tocar tablas existentes ni datos: al desplegar, todas las entradas cuentan como nuevas. Se
deshace con una migración que borre las dos tablas (no hay datos hasta la #151).
