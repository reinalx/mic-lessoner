## Context

Ver proposal.md (Why). Lo que ya existe y condiciona el diseño (change `67-resumen-periodo`, mergeado en #136):

- `domain/metrics`: `DateRange` (con `days`, `start(zone)` y `end(zone)` exclusivo), `PeriodCounts`
  (`errors`, `improvements`, `finishedClasses`, `finishedClassErrors`), `PeriodMetrics.of(counts)` (media y proporción
  a un decimal `HALF_UP`, `hasData`), `Trend` (`BETTER`, `WORSE`, `SAME`) con `whenFewerIsBetter(difference)`.
- `MetricsRepository.countBetween(ownerId, start, end): PeriodCounts`, implementado en `MetricsPostgresqlAdapter` con
  tres consultas QueryDSL (totales por `occurredAt`, clases terminadas por `startedAt` y errores de esas clases). Las
  entradas eliminadas quedan fuera por `@SQLRestriction`.
- `MetricsController` implementa `MetricsApi` (tag `metrics`), valida la zona con `regionZone(timeZone)` y lanza
  `InvalidRequestParameterException(campo)` para el `400`. `GlobalExceptionHandler` ya responde `400 VALIDATION_ERROR`
  con el campo si falta un parámetro o no se puede convertir (fecha o enum).
- Hay un `Clock` en `boot` (`ClockConfig`) que ya usan los handlers de comandos.
- Precedente de contar por tramos con una consulta por tramo: `ListClassSessionsHandler` con
  `countFinishedStartedBetween` por mes.

## Goals / Non-Goals

**Goals:**
- Un único endpoint con todo lo que pinta la sección Evolución: serie, marcas de periodo en curso y elegido, bloques,
  tendencia y comparación de cada periodo, con las reglas de juicio en el dominio y sus tests.
- Mismos criterios de conteo que el resumen, para que el periodo elegido cuadre en las dos secciones.

**Non-Goals:**
- Decidir la granularidad en el servidor.
- Optimizar las consultas más allá de lo que pide el volumen de un único usuario.

## Decisions

### 1. Endpoint: el cliente manda el periodo elegido y la granularidad

`GET /api/metrics/evolution?from&to&granularity&timeZone`, todos obligatorios.

- La granularidad sale del atajo y no de la duración del tramo: «Mes» del 1 al 10 dura 10 días y va por meses, mientras
  que un rango propio de 10 días va por semanas. Los atajos los resuelve la SPA (design de `67-resumen-periodo` §1), así
  que también decide `granularity`. Alternativa descartada: `?preset=MONTH`, que obliga a mover los atajos al servidor.
- `to` fija el final de la serie (el periodo que lo contiene). Con los atajos es hoy, así que la serie acaba en el
  periodo en curso, como dice la historia. Con fechas propias en el pasado la serie acaba en ese rango, para que la
  gráfica pueda marcarlo (si acabara siempre hoy, un rango de marzo podría quedar fuera de las 12 semanas).
- `from` solo sirve para marcar `inSelection`; no recorta la serie.
- No se valida que las fechas sean futuras: la SPA no las permite y un tramo futuro solo da ceros.

### 2. Contrato

```yaml
MetricsEvolution:            # todos required
  granularity: EvolutionGranularity       # enum [WEEK, MONTH]
  periods: EvolutionPeriod[]              # del más antiguo al más reciente, maxItems 12; [] sin actividad
  trend: EvolutionTrend

EvolutionPeriod:             # todos required
  period: DateRange                       # semana lunes–domingo o mes natural, completos
  metrics: PeriodMetrics                  # el mismo esquema del resumen
  inProgress: boolean                     # contiene hoy en timeZone
  inSelection: boolean                    # comparte algún día con from–to
  block: TrendBlock | null                # enum [RECENT, PREVIOUS]
  comparison: PeriodComparison | null     # null sin media o sin periodo anterior con clases en la serie

PeriodComparison:            # todos required
  period: DateRange                       # el periodo con el que se compara
  errorsPerClass: number                  # su media
  difference: number                      # media del periodo − errorsPerClass, ya redondeadas
  trend: MetricTrend

EvolutionTrend:              # todos required
  recent: TrendBlockAverage
  previous: TrendBlockAverage
  difference: number | null               # null si no hay veredicto
  trend: MetricTrend | null               # null = sin veredicto (algún bloque sin clases terminadas)

TrendBlockAverage:           # todos required
  period: DateRange                       # 4 semanas o 3 meses
  classes: int32 ≥ 0
  errorsPerClass: number | null           # un decimal; null si classes = 0
```

- Se reutilizan `DateRange`, `PeriodMetrics` y `MetricTrend` del resumen; anulables con `allOf` + `nullable: true` y
  decimales como `type: number` sin `format` (`BigDecimal`), como en `67-resumen-periodo`.
- `block` en cada periodo y las fechas de cada bloque en `trend`: la SPA dibuja la media de cada bloque sobre sus
  periodos sin hacer cuentas de fechas.
- El servidor da los veredictos (tendencia y comparación de cada periodo) y no solo los valores: la tolerancia del
  10 % y el caso de media anterior cero son reglas de la historia y viven en el dominio, como las del resumen.
- La comparación de cada periodo (añadida en el diseño) va en la respuesta y no en una segunda petición: sale de los
  mismos contadores y la pantalla la necesita al instante, al tocar.
- Las fechas de los periodos son las del periodo completo (el mes en curso es 1–31 dic). Recortar a hoy el texto o el
  filtro de Registros es cosa de la SPA, que ya conoce hoy.

### 3. Qué cuenta en cada periodo: los mismos criterios que el resumen

Errores y mejoras por `occurredAt`; clases y media por las clases terminadas que empezaron en el periodo, con todos sus
errores (design de `67-resumen-periodo` §3). Así, con «Semana» o «Mes», el periodo marcado de la gráfica da las mismas
cifras que el resumen de arriba, y «Ver los N registros» abre en Registros (que filtra por `occurredAt`) exactamente N
registros.

- La propuesta funcional dice que cada clase cae en el periodo en que empezó y un registro sin clase en el de su fecha.
  Coincide con este criterio salvo en dos bordes: un registro apuntado en un periodo y asignado después a una clase de
  otro (#75), o una clase que cruza la medianoche del domingo o del último día del mes. En esos bordes el registro cuenta
  en los totales del periodo en que se apuntó, y en la media de su clase. Alternativa descartada: contar los registros de
  una clase en el periodo de la clase, que haría que el periodo marcado no cuadrara con el resumen y que «Ver los N
  registros» abriera otro número.

### 4. Dominio (`domain/metrics`, sin Spring)

- `EvolutionGranularity` (`WEEK`, `MONTH`): `periodContaining(day): DateRange` (lunes–domingo con
  `TemporalAdjusters.previousOrSame(MONDAY)`; mes del día 1 al último), `previous(period): DateRange` y `blockSize`
  (4 o 3).
- `EvolutionPeriods.endingAt(to, granularity, count = 12): List<DateRange>`: los 12 periodos que acaban en el que contiene
  `to`. Siempre se cuentan los 12 (los bloques necesitan 8 semanas o 6 meses, que caben); luego se quitan los anteriores
  a la primera actividad.
- `Trend.betweenAverages(current, previous): Trend`: media anterior 0 → `SAME` si la actual es 0, `WORSE` si no;
  `|actual − anterior| < anterior × 0.1` → `SAME`; si no, `whenFewerIsBetter`. Se aplica sobre los valores ya redondeados,
  para que el texto («4,6 frente a 5,0») cuadre con el veredicto.
- `TrendBlockAverage.of(period, counts)` suma los `PeriodCounts` del bloque y calcula la media con el mismo redondeo que
  `PeriodMetrics` (no la media de las medias).
- `MetricsEvolution.of(granularity, counted: List<Pair<DateRange, PeriodCounts>>, selection: DateRange, today: LocalDate,
  firstActivity: LocalDate?)`: marca `inProgress`, `inSelection` y `block`; calcula la tendencia sobre los 12 contados;
  recorta los periodos anteriores al de `firstActivity` (todos si es `null` o posterior al último); y calcula la
  `comparison` de cada periodo con el anterior con clases dentro de la serie.

### 5. Aplicación

- Query `ports/input/queries/getmetricsevolution/`: `GetMetricsEvolutionQuery(selection: DateRange, granularity:
  EvolutionGranularity, zone: ZoneId)`, `GetMetricsEvolutionUseCase` y `GetMetricsEvolutionHandler`
  (`@Transactional(readOnly = true)`, con `CurrentOwner` y `Clock`). Calcula hoy con `LocalDate.now(clock.withZone(zone))`,
  los 12 periodos, sus contadores con `countBetween(ownerId, period.start(zone), period.end(zone))` y la primera
  actividad, y compone `MetricsEvolution`.
- `MetricsRepository.firstActivityAt(ownerId): Instant?`: el menor de la primera `occurredAt` de sus entradas y el
  primer `startedAt` de sus clases. El handler lo pasa a día con la zona.

### 6. Persistencia (`MetricsPostgresqlAdapter`)

- `firstActivityAt`: dos `min` (QueryDSL) filtrados por `ownerId`, sobre `ix_entry_owner_occurred_at` y el índice de
  clases por propietario; se devuelve el menor de los dos.
- Los contadores reutilizan `countBetween` por periodo: 12 × 3 consultas sencillas sobre índices, más las dos de la
  primera actividad. Alternativa descartada: agrupar por `date_trunc(... at time zone ...)` en SQL nativo, que se sale de
  la convención de QueryDSL, se salta el `@SQLRestriction` de las eliminadas y duplica en SQL la regla de semanas y meses
  que ya está en el dominio. Con el volumen de un único usuario no compensa; ver riesgos.

### 7. API REST

- `v1/services/metrics/metrics-evolution.yml`: `GET`, `tags: [metrics]`, `operationId: getMetricsEvolution`,
  `security: sessionCookie`; respuestas `200 MetricsEvolution`, `400 BadRequest`, `401 Unauthorized` y
  `500 InternalServerError`. `granularity` como `$ref` a `EvolutionGranularity`, que se reutiliza en la respuesta.
- `MetricsController.getMetricsEvolution`: `regionZone(timeZone)`, `InvalidRequestParameterException("to")` si `to <
  from` (el mismo `dateRange` privado que ya usa el resumen), y el caso de uso. `MetricsRestMapper.toDto(evolution)`.

## Risks / Trade-offs

- [Unas 38 consultas por petición] → Todas por índice y de un solo usuario; el listado de clases ya hace lo mismo por
  meses. Si se nota la latencia, se sustituye `countBetween` por una consulta agrupada por tramos (un `CASE` con los
  límites de cada periodo) sin cambiar el contrato.
- [Criterio de conteo frente a la letra de la propuesta funcional] → Ver §3: solo difiere en dos bordes raros y a cambio
  el periodo marcado cuadra con el resumen y con Registros. Se avisa al usuario al publicar la propuesta.
- [Rango propio en el pasado] → La serie acaba en el periodo que contiene `to` y la tendencia compara los bloques que
  acaban ahí (§1). Con los atajos no cambia nada: acaba hoy.
- [Comparación de un periodo con uno fuera de la serie] → Solo se compara dentro de las 12 contadas, que es lo que se ve;
  el primer periodo visible con media puede quedarse sin comparación aunque haya historia anterior.
- [Cambio de horario] → `DateRange.start/end(zone)` ya resuelve los días de 23 o 25 horas.
