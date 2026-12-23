## Context

Ver proposal.md (Why) y specs/. Lo que condiciona el diseño (código leído en `origin/main`, c2c1e27; el índice de OpenLore es
del 21 de diciembre, anterior al código de los repasos, y no lo encuentra: conviene pasar `openlore analyze` antes de
empezar):

- `review_item` guarda el estado de cada entrada repasada: `level`, `mastered`, `reviewed_at`, `due_at` y `lapses`, que ya suma
  1 en cada fallo, también en el nivel 1. `PracticeInvalidation.forget()` borra la fila al editar la frase original o la
  corregida, así que sus contadores empiezan de cero solos. Al eliminar una entrada la fila se conserva (por si se deshace)
  y `EntryDb` la oculta con `@SQLRestriction`.
- `practice_question` guarda cada respuesta: `grade`, `elapsed_ms`, `answered_at` y el nivel antes y después
  (`level_before` nulo = era nueva). `practice_test`, `outcome` y `ended_at`.
- `PracticeTestResult.of(test)` calcula el porcentaje y el tiempo cargando el repaso entero con sus preguntas.
- `ListClassSessionsHandler` es el patrón de lista por páginas con totales por mes: `SearchResult`, `MonthRange.of(month,
  zone)` y `regionZone(timeZone)` en el controlador.
- La SPA pide `GET /practice/summary` en todas las pantallas (es el punto del menú), y `GET /entries/{id}` al abrir una
  entrada.

### ¿Basta lo que ya se guarda?

| Lo que pide la historia | De dónde sale |
|---|---|
| Nuevas, por nivel y dominadas | `entry` y `review_item` |
| Fallos de una entrada | `review_item.lapses` |
| Aciertos de una entrada | No está: columna `hits` (decisión 1) |
| Cuándo quedó dominada | No está: columna `mastered_at` (decisión 1) |
| Repasos, su porcentaje y su tiempo | `practice_test` y `practice_question`, al leer (decisión 3) |

## Goals / Non-Goals

**Goals:**
- Que la SPA pinte Tests, las tres listas y el bloque de repaso sin aplicar ninguna regla ni sumar nada.
- Que lo respondido antes de esta versión cuente desde el primer día.

**Non-Goals:**
- Tocar cómo se preparan, se responden o se terminan los repasos.

## Decisions

### 1. Aciertos y fecha de dominada en `review_item`

`V202612231000__add_review_hits_and_mastered_at.sql`:

- `hits INTEGER NOT NULL DEFAULT 0`, `mastered_at TIMESTAMPTZ` y `CHECK (mastered = (mastered_at IS NOT NULL))`, creado después
  de rellenar.
- Relleno desde `practice_question`, por entrada y solo con las respuestas desde la última vez que fue nueva (`answered_at` >=
  el máximo `answered_at` con `level_before` nulo):
  - `hits` = las que no son `WRONG`;
  - `mastered_at` = la última que la dominó (`mastered_after` y no `mastered_before`); si no hay ninguna, `reviewed_at`.

`MemoryState` gana `hits` y `masteredAt`, y `answered(...)` los mantiene: `hits` suma 1 si no es `WRONG`; `masteredAt` es `at` al
pasar a dominada, se conserva si ya lo estaba y es nulo al fallar. Editar la frase no necesita código nuevo: ya borra la fila.

Alternativa descartada: calcularlos al leer desde `practice_question`. Obligaría a buscar en cada consulta la última vez que
la entrada fue nueva, y ordenar las dominadas por esa fecha con páginas sería una consulta mucho más cara y difícil de leer.

### 2. Contrato

Todo en el tag `practice`, con `sessionCookie` y `400`, `401` y `500` como los demás; `GET /entries/{id}` conserva sus
respuestas.

```yaml
GET /practice/progress                getPracticeProgress  -> PracticeProgress
GET /practice/tests                   listPracticeTests    -> PracticeTestPage
    ?timeZone (obligatorio) &page (0) &size (1..50, 20)
GET /practice/entries                 listPracticeEntries  -> PracticeEntryPage
    ?filter=STRUGGLING|MASTERED (obligatorio) &page &size
GET /entries/{id}                     EntryDetail gana review: EntryReview | null

# Todos los campos required
PracticeProgress:
  newEntries:        int32 >= 0
  levels:            PracticeLevel[5]          # del 1 al 5; {level: 1..5, entries: int32}
  masteredEntries:   int32 >= 0
  results:           PracticeResults | null    # null con menos de 2 repasos completos
  strugglingEntries: int32 >= 0
  topStruggling:     PracticeEntry[0..3]
  finishedTests:     int32 >= 0                # completos + incompletos con respuestas
  lastTests:         PracticeTestOverview[0..3]

PracticeResults:
  completedTests:  int32 >= 2                  # en total
  scorePercentage: int32 0..100                # sobre las preguntas de tests, sumadas
  tests:           PracticeTestOverview[2..10] # del más antiguo al más reciente

PracticeTestOverview:
  id:              uuid
  status:          COMPLETED | ABANDONED
  finishedAt:      date-time
  questions:       int32 1..20
  answered:        int32 1..20
  scorePercentage: int32 0..100
  elapsedMs:       int64 >= 0

PracticeTestPage:   { items: PracticeTestOverview[], months: PracticeMonth[], abandonedTests: int64,
                      page, size, totalElements, totalPages }
PracticeMonth:      { month: "YYYY-MM", testCount: int64 }

PracticeEntry:      { entryId: uuid, sentence: string, changes: TextRange[], review: EntryReview }
PracticeEntryPage:  { items: PracticeEntry[], page, size, totalElements, totalPages }

EntryReview:
  level:          int32 1..5
  mastered:       boolean
  dueAt:          date-time
  masteredAt:     date-time | null
  correctAnswers: int32 >= 0                   # con y sin pista
  wrongAnswers:   int32 >= 0
```

- **Una consulta para Tests**, y no una por sección: se ven a la vez y así hay una sola carga y un solo error. No se amplía
  `/practice/summary` porque la SPA lo pide en todas las pantallas para el punto del menú.
- **`review` dentro de `EntryDetail`**, como `classSession`: el detalle no hace otra petición ni gana otro estado de error.
  Alternativa descartada: `GET /practice/entries/{id}`.
- **Una ruta con `filter`** para las dos listas de entradas: mismos datos y mismas páginas; solo cambian la condición y el
  orden.
- `correctAnswers`, y no `correct`: en el resultado de un repaso `correct` es «sin pista», y aquí cuenta también con pista.
- `levels` como lista de cinco y no como cinco campos: la SPA la recorre para pintar las barras.

### 3. Repasos: totales al leer, en una consulta

`PracticeTestOverview(id, status, finishedAt, questions, answered, wrong, elapsed)` en `domain/practice`. La fórmula del
porcentaje se saca de `PracticeTestResult` a una función compartida (`scorePercentage(answered, wrong)`), que usan el resultado,
cada repaso y el resumen, este con las sumas.

`PracticePostgresqlAdapter` agrupa `practice_question` por repaso (preguntas no saltadas, respondidas, falladas y suma de
`elapsed_ms`) en una sola consulta, con `ended_at` no nulo y alguna respondida. La misma consulta, con distinto filtro y tamaño,
da la página, los 3 últimos y los 10 últimos completos. Cargar los agregados traería 20 preguntas con sus ejercicios por
repaso.

Alternativa descartada: guardar los totales al terminar el repaso. Son otra migración y un dato que mantener; con unas
decenas de repasos al mes, sumar al leer no cuesta nada.

### 4. Se resiste: la regla en el dominio

`domain/practice/Struggling` con los dos números de la propuesta (mínimo 2 fallos y por debajo del nivel 4). El adaptador
construye con ellos la condición de QueryDSL; una dominada está siempre en el nivel 5, así que queda fuera sin otra
condición. Orden: `lapses` y `reviewed_at` descendentes y `entry_id`. Dominadas: `mastered_at` descendente y `entry_id`.

Las listas leen solo las columnas que usan (`original_text`, `corrected_text` y las de `review_item`), sin las etiquetas ni la
clase de la entrada. `changes` sale de `SentenceDiff`, como en el resultado.

### 5. Casos de uso

- `getpracticeprogress`: sin parámetros. `readOnly`; no necesita la zona porque no habla de «hoy».
- `listpracticetests(zone, page, size)`: página, meses de la página con `MonthRange` y `abandonedTests`.
- `listpracticeentries(filter, page, size)`.
- `GetEntryHandler` añade `practiceRepository.findReviewItem(owner, id)` a `EntryDetail`.

## Risks / Trade-offs

- [El relleno se equivoca con algún historial] → Test de la migración sobre datos anteriores: editada a mitad, dominada,
  fallada tras dominarla, vuelta a dominar y eliminada. Se comprueba además que `lapses` coincide con los fallos contados
  igual.
- [La restricción de `mastered_at` rompe los tests que insertan dominadas a mano] → Se actualizan en la misma tarea; a cambio,
  la lista de dominadas no puede tener fechas vacías.
- [`EntryDetail` cambia: los mocks de la SPA que lo construyen tendrán que añadir `review`] → Lo hace reinalx/spa-lessoner#100
  al sincronizar el contrato. La SPA publicada ignora el campo.
- [Un repaso puede terminar justo en el mismo instante que otro] → `id` desempata, para que las páginas no repitan ni pierdan
  filas.

## Migration Plan

Se publica antes que reinalx/spa-lessoner#100: la SPA nueva pide rutas que el backend anterior no tiene. La migración solo
añade columnas y una restricción. La versión anterior del backend no escribe `mastered_at`, así que con ella dominar una entrada
o fallar una dominada daría error: si hubiera que volver atrás, se elimina antes la restricción.
