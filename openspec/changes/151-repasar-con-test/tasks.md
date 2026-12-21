## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#97)

- [ ] 1.1 Rama `feat/151-repasar-con-test` apilada sobre `feat/148-resumen-repaso` (PR draft contra esa rama, con
  `Closes #151` y «PR apilada sobre #<PR de la #148>»). Es grande: se puede partir en dos PRs apiladas, contrato y
  dominio (grupos 1–3, `Part of #151`) y el resto encima (`Closes #151`).
- [ ] 1.2 `v1/components/practice/components.yml` con `StartPracticeTestRequest`, `PracticeTest`, `PracticeQuestion`,
  `PracticeExercise`, `PracticeGap`, `PracticeAnswerRequest`, `PracticeAnswerResult` y `PracticeCorrection` (design.md
  §1): `required`, enums, límites (`maxItems`, `maxLength`, `minimum`/`maximum`), `$ref` a `EntryType` y `TextRange` de
  `entries` y anulables con `allOf` + `nullable: true`; descripciones en inglés de cada campo («"" means nothing»).
- [ ] 1.3 `v1/services/practice/practice-tests.yml`, `practice-tests-detail.yml`, `practice-tests-answers.yml` y
  `practice-tests-abandon.yml` con las operaciones, seguridad y respuestas de design.md §1 (códigos de `409` y `400`
  descritos en cada respuesta); paths y esquemas en `openapi-rest.yml`.
- [ ] 1.4 Verificar que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores y que
  `./mvnw -pl api-rest -am generate-sources` genera las cuatro operaciones en `PracticeApi` y sus DTO.

## 2. Dominio: ejercicios y corrección (`domain/practice`)

- [ ] 2.1 `SentenceDiff` (design.md §3). Verificar con tests los ejemplos de la spec «Tipo de ejercicio»: una parte,
  dos partes, palabra que faltaba, palabra que sobraba, tres partes, más de la mitad, solo mayúsculas o puntuación;
  rangos de lo cambiado en la corregida.
- [ ] 2.2 `Exercise` (`ChooseCorrect`, `FillGap`, `Gap`), `GapMode` y `ExerciseFactory` con `Random`. Verificar con
  tests (semilla fija): tipo y `parts` de cada ejemplo; opciones con la correcta, lo dicho (`""` si faltaba) y el
  distractor de otra entrada con etiqueta en común, sin repetidos; dos huecos con opciones propias; modo `CHOICE`/`WRITE`
  por nivel, top 3 de etiquetas y recuperación tras dos fallos escribiendo.
- [ ] 2.3 `AnswerMatcher`. Verificar con tests las tolerancias de la spec: mayúsculas, espacios, puntuación final,
  apóstrofos, `I'm`/`I am`, `don’t`/`do not`, `can't`/`cannot`/`can not`, `'s` y `'d` con sus dos formas, y que otra
  palabra no vale.
- [ ] 2.4 `ErrorCode` con los seis códigos del repaso (design.md §1).

## 3. Dominio: selección, niveles y repaso

- [ ] 3.1 `PracticeCandidate`, `TopErrorTags` y `PracticeSelection` (design.md §4). Verificar con tests los escenarios
  de «Qué entradas entran y en qué orden»: días de espera, fallos, nuevas por etiqueta, máximo 20 y frases idénticas
  fuera.
- [ ] 3.2 `MemoryState` con `lapses`, `writingFailureStreak`, `recoveryHits`, `NEW` y `answered(grade, mode, at)`
  (design.md §5), y su `DomainGenerator`. Verificar con tests los escenarios de «Nivel de la entrada tras responder» y
  los contadores de recuperación.
- [ ] 3.3 `PracticeTest`, `Question`, `Answer`, `AnswerOutcome` y `Step` (design.md §6). Verificar con tests:
  `CHOOSE` y `WRITE` con acierto y fallo, `RETRY`, `HINT`, `SOLUTION`, tiempo sumado, dos huecos, pasos que no tocan
  (`INVALID_PRACTICE_ANSWER`), pregunta que no es la actual o saltada (`PRACTICE_QUESTION_UNAVAILABLE`), repaso
  terminado (`PRACTICE_TEST_FINISHED`), reintentos idempotentes (también la última), terminar en la última, abandonar
  (y abandonar dos veces) y `skip` (actual, futura, respondida, última pendiente con y sin respondidas).

## 4. Casos de uso (`application`)

- [ ] 4.1 `PracticeRepository` ampliado (design.md §10).
- [ ] 4.2 `StartPracticeTestCommand`/`UseCase`/`Handler` (design.md §11). Verificar con tests MockK + Instancio: bloquea
  al propietario; devuelve el repaso a medias sin preparar otro; `NOTHING_TO_PRACTICE` sin candidatos; pide los errores
  por etiqueta de los últimos 30 días con el `Clock`; `endOfToday` con la zona; guarda un repaso de hasta 20.
- [ ] 4.3 `AnswerPracticeQuestion…` (design.md §7). Verificar con tests: bloquea el repaso; guarda repaso y
  `ReviewItem` en una respuesta definitiva (lo crea si la entrada era nueva); no toca el `ReviewItem` en `RETRY` ni en un
  reintento; `PRACTICE_TEST_NOT_FOUND` con otro propietario.
- [ ] 4.4 `AbandonPracticeTest…` y `GetPracticeTest…`. Verificar con tests sus casos de la spec.
- [ ] 4.5 `EditEntryHandler` y `DeleteEntryHandler` con el efecto en los repasos (design.md §8). Verificar con tests: editar
  la original o la corregida borra el `ReviewItem` y salta la pregunta; editar explicación, etiquetas, tipo o clase no
  hace nada en `practice`; eliminar salta la pregunta y conserva el `ReviewItem`.
- [ ] 4.6 Registrar con `record_decision` las decisiones de design.md §7 (dos agregados en una transacción) y §9
  (ejercicio en JSONB).

## 5. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 5.1 Migración `practice_tests` (design.md §9), `PracticeQuestionDb`, `PracticeTestDb` y `ReviewItemDb` ampliados y
  sus mappers (ejercicio en JSONB). Verificar que Flyway migra y Hibernate valida al arrancar los IT.
- [ ] 5.2 `PracticePostgresqlAdapter` con los métodos nuevos. Verificar en `boot/.../persistence/PracticeRepositoryIT`:
  candidatos (nuevas y vencidas antes de `endOfToday`, sin eliminadas, con etiquetas); fuentes de distractores por
  etiqueta; repaso guardado y leído con sus preguntas en orden y el ejercicio intacto; `questions`, `answered` y
  `last_answered_at` coherentes con las preguntas; `findTestForUpdate` y `lockOwner` bloquean; borrar un repaso borra sus
  preguntas; purgar una entrada deja `entry_id` nulo y la copia; todo filtrado por propietario.

## 6. API REST (`api-rest`)

- [ ] 6.1 `PracticeController` (nuevas operaciones) y `PracticeRestMapper` (design.md §11). Verificar con
  `PracticeControllerTest`: `201` y `200` al preparar; `400 VALIDATION_ERROR` con `timeZone` no válida sin llamar al
  caso de uso; JSON de cada tipo de ejercicio (`options` `null` en `WRITE` pendiente, presentes en `WRITE_FAILED`);
  `PracticeAnswerResult` con `correction` `null` en `RETRY` y `changes` en `sentence`.

## 7. Integración (`boot`)

- [ ] 7.1 Bean `kotlin.random.Random` en `boot/config`, sustituible por uno con semilla en los IT.
- [ ] 7.2 `boot/.../practice/PracticeTestIT` (`@IntegrationTest`) con los escenarios de la spec de `practice` de este
  change: preparar (20 de 45, 6, a medias, nada para repasar, dos a la vez), orden de las preguntas, ejercicios y
  opciones, responder cada paso hasta terminar, reintentos, fuera de orden, tolerancias, niveles y plazos en el resumen
  (`GET /api/practice/summary`), abandonar, editar y eliminar entradas durante un repaso, `401` sin sesión, `403` sin
  CSRF y otro propietario fuera.

## 8. Cierre

- [ ] 8.1 `./mvnw verify` en verde (Spotless/ktlint y cobertura JaCoCo incluidos) y checklist de la definición de hecho
  de #151 marcado.
