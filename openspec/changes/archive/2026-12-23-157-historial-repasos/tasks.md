## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#100)

- [x] 1.1 Rama `feat/157-historial-repasos` desde `main` actualizada y PR en borrador con `Closes #157`. Verificar con `gh pr
  view` que apunta a `main`.
- [x] 1.2 Esquemas de design.md §2 en `v1/components/practice/components.yml` (todos los campos `required`, límites, `$ref` a
  `TextRange` y descripciones en inglés) y `review` en `EntryDetail`; `practice-progress.yml`, `practice-entries.yml` y el
  `get` de `practice-tests.yml`; paths y esquemas en `openapi-rest.yml`. Verificar que `npx @redocly/cli lint
  apis/openapi/lessoner/openapi-rest.yml` no da errores y que `./mvnw -pl api-rest -am generate-sources` genera
  `getPracticeProgress`, `listPracticeTests` y `listPracticeEntries` en `PracticeApi`.

## 2. Dominio (`domain/practice`)

- [x] 2.1 `hits` y `masteredAt` en `MemoryState` (design.md §1). Verificar con tests: suma al acertar con y sin pista y no al
  fallar; `masteredAt` al dominarla en el nivel 5, igual al acertarla otra vez con y sin pista, nulo al fallarla y nuevo al
  volver a dominarla; `lapses` y el resto, como antes.
- [x] 2.2 `scorePercentage` compartido, `PracticeTestOverview`, el resumen de los últimos repasos completos y la regla de lo que
  se resiste (design.md §3 y §4). Verificar con tests: 71 con 5 de 7; 50 con 10 de 10 y 5 de 20; sin resumen con 0 y 1
  completos; `tests` del más antiguo al más reciente; y los tests de `PracticeTestResult`, en verde sin cambios.

## 3. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 3.1 `V202612231000__add_review_hits_and_mastered_at.sql`, `ReviewItemDb` y `PracticeMapper` (design.md §1). Verificar con
  un IT que migra hasta `202612221000` en un esquema o base de datos aparte, inserta historiales (acertada y fallada, con
  pista, editada a mitad, dominada, dominada y fallada, vuelta a dominar, eliminada y sin respuestas), migra y comprueba
  `hits`, `mastered_at` y la restricción.
- [x] 3.2 Repasos anteriores en `PracticeRepository` y `PracticePostgresqlAdapter`: página, últimos N (todos o solo completos),
  totales y total por mes, con una consulta agrupada (design.md §3). Verificar en `PracticeRepositoryIT`: deja fuera el repaso
  a medias, el abandonado sin respuestas y los de otro propietario; no cuenta las saltadas; páginas sin repetidos con dos
  repasos del mismo instante.
- [x] 3.3 Entradas por nivel, que se resisten y dominadas, por páginas y con sus totales (design.md §4). Verificar en
  `PracticeRepositoryIT`: orden y desempates; nivel 3 dentro y nivel 4 fuera; un fallo fuera; eliminadas y de otro
  propietario fuera; la suma de nuevas, niveles y dominadas da el total.

## 4. Casos de uso (`application`)

- [x] 4.1 `getpracticeprogress`, `listpracticetests` y `listpracticeentries` con sus read models (design.md §5). Verificar con
  tests MockK + Instancio: usan el propietario actual; `results` nulo con menos de 2 completos; un total por cada mes de la
  página, en la zona pedida; ninguna consulta de meses con la página vacía.
- [x] 4.2 `review` en `EntryDetail` y `GetEntryHandler`. Verificar con sus tests: con estado de repaso y sin él.

## 5. API REST (`api-rest`)

- [x] 5.1 Las tres operaciones en `PracticeController` y `PracticeRestMapper`, y `review` en `EntryRestMapper`. Verificar con
  `PracticeControllerTest` y `EntriesControllerTest`: el JSON completo, `results`, `masteredAt` y `review` como `null`
  explícito, y `400` con una zona que no existe, sin `filter`, con otro valor, y con `size` 0 y 51.

## 6. Integración (`boot`)

- [x] 6.1 `PracticeProgressIT`, `PracticeTestListIT` y `PracticeEntryListIT` (`@IntegrationTest`), respondiendo repasos por la API,
  con los escenarios de specs/practice/spec.md de este change. Verificar que cada repaso de la lista coincide con su
  `GET /api/practice/tests/{id}/result`.
- [x] 6.2 Escenarios nuevos en `EntryDetailIT`: repasada, nueva, frase editada y explicación editada. Verificar que pasan junto
  a los que ya había.

## 7. Cierre

- [x] 7.1 `./mvnw verify` en verde (Spotless/ktlint y cobertura JaCoCo incluidos) y checklist de la definición de hecho de #157
  marcado.
