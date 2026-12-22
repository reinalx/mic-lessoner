## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#98)

- [x] 1.1 Rama `feat/154-resultado-repaso` apilada sobre `feat/151-repasar-con-test` (PR draft contra esa rama, con
  `Closes #154` y «PR apilada sobre #<PR de la #151>»). Verificar con `gh pr view` que la base es la rama de la #151.
- [ ] 1.2 `PracticeTestResult` y `PracticeTestAnswer` en `v1/components/practice/components.yml` (design.md §1): todos los
  campos `required`, enums, límites, `$ref` a `EntryType` y `TextRange` de `entries` y descripciones en inglés.
  `v1/services/practice/practice-tests-result.yml` con la operación y sus dos códigos de `404`; path y esquemas en
  `openapi-rest.yml`. Verificar que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores y que
  `./mvnw -pl api-rest -am generate-sources` genera `getPracticeTestResult` en `PracticeApi`.

## 2. Dominio (`domain/practice`)

- [ ] 2.1 Lo escrito se conserva al ver la solución y `Question.entryId` admite nulo (design.md §4). Verificar con un test
  de `PracticeTest`: `WRITE` fallado y después `SOLUTION` deja la pregunta respondida con su `writtenAttempt`, con uno y
  con dos huecos.
- [ ] 2.2 `ErrorCode.PRACTICE_RESULT_NOT_FOUND` (404) y `PracticeTestResult` con `PracticeTest.result()` (design.md §2).
  Verificar con tests: totales y orden; 85 %, 71 % y 100 %; perfecto, y no perfecto con una pista o abandonado; tiempo
  sumado; saltadas y pregunta en `WRITE_FAILED` fuera; `response` de elegir, hueco, dos huecos, pista fallada y solución;
  `mastered` en el nivel 5 y no si ya estaba dominada; `restarted` desde el nivel 2 y desde dominada, y no desde el nivel 1
  ni si era nueva; `PRACTICE_RESULT_NOT_FOUND` a medias y abandonado sin responder.

## 3. Caso de uso (`application`)

- [ ] 3.1 `EntryRepository.findExistingIds(ownerId, ids)`, `PracticeTestResultDetail` y
  `GetPracticeTestResultQuery`/`UseCase`/`Handler` (design.md §3). Verificar con tests MockK + Instancio: busca con el
  propietario actual, `PRACTICE_TEST_NOT_FOUND` si no existe, y devuelve qué entradas siguen existiendo.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 4.1 `findExistingIds` en `EntryPostgresqlAdapter`. Verificar en su IT de `boot`: deja fuera las eliminadas y las de
  otro propietario, y con una lista vacía devuelve vacío.
- [ ] 4.2 Verificar en `PracticeRepositoryIT` que un repaso guardado tras `SOLUTION` se lee con `written_attempt`, y que un
  repaso cuya entrada se ha purgado se lee con `entryId` nulo y la copia de sus frases.

## 5. API REST (`api-rest`)

- [ ] 5.1 `getPracticeTestResult` en `PracticeController` y su mapeo en `PracticeRestMapper`. Verificar con
  `PracticeControllerTest`: el JSON completo, `entryId` `null` si la entrada ya no existe, `changes` como rangos de
  `sentence` y los dos `404`.

## 6. Integración (`boot`)

- [ ] 6.1 `boot/.../practice/PracticeTestResultIT` (`@IntegrationTest`) con los escenarios de la spec de este change:
  terminado, abandonado con y sin respuestas, a medias, saltadas, ver la solución, dominadas y vuelven a empezar,
  resultado igual tras repasar, editar, eliminar, restaurar y purgar la entrada, `401` y otro propietario. Verificar que
  pasan con `./mvnw -pl boot -am verify`.

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (Spotless/ktlint y cobertura JaCoCo incluidos) y checklist de la definición de hecho de
  #154 marcado.
