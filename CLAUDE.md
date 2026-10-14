# Lessoner — backend (`mic-lessoner`)

Lessoner es una app personal para aprender inglés a partir de los errores: registrar lo que se dijo mal,
la forma correcta, la explicación y etiquetas, agrupado en sesiones de clase, y ver métricas de evolución.
Este repo es el backend y el repo principal del proyecto (épicas, historias, diseño y backend). La SPA vive
en `reinalx/spa-lessoner`.

@CONTRIBUTING.md

## Reglas para Claude

- **Nunca mergees una PR ni escribas en `main`.** Ni `gh pr merge`, ni merges por la API, ni `git merge`, ni
  `git push` a `main`. Las PR las aprueba y mergea un humano. El hook `.claude/hooks/guard-trunk.py` lo
  bloquea; no intentes esquivarlo.
- **Tablero** (ver «Estados del Project» en CONTRIBUTING): solo empiezas issues en `Ready` o las que el usuario
  te mande explícitamente. La tarjeta pasa sola a `In progress` al abrir la PR en borrador y a `In review` al
  marcarla *ready*: el workflow *Project status* lee los `Closes #N` del cuerpo, así que nunca falten. Nunca la
  mueves a `Ready` (la aprueba el usuario) ni a `Done` (es automático al cerrarse la issue). Las historias y
  épicas siguen solas a sus sub-issues (ver «Estado de las issues padre»): no las muevas; si mueves una issue a
  mano porque el usuario te lo pide, lanza después `gh workflow run project-status.yml -R reinalx/<repo> -f issue=<nº>`.
- **Al especificar una issue** (cuando te lo piden): `/opsx:propose`, resumen de *proposal*, *design* y *tasks*
  como comentario en la issue, y para. Sin rama, sin PR y sin mover la tarjeta.
- **Al empezar cualquier issue**, antes de escribir código:
  1. Rama `<tipo>/<nº>-<slug>` desde `main` actualizada o, si va apilada, desde la rama anterior del stack.
  2. Commit vacío `chore: start #<nº>`, push y PR draft `#<nº> <Título corto>` con `Closes #<nº>`, contra
     `main` o contra la rama anterior (`--base <rama-anterior>`).
  3. Issue a `In progress` en el Project.
  4. Si tiene un change de OpenSpec aprobado, sus ficheros son el primer commit; después, `/opsx:apply`.
- **PRs apiladas**, como describe CONTRIBUTING: no esperas a que se mergee una PR para seguir; lo que depende
  de ella va encima, y las subtareas se agrupan en PRs con sentido (ni una por método ni una que lo haga todo).
  Tras mergearse la de abajo, las de encima se rebasan con `--onto`, nunca con `git merge`.
- **Al terminar**: `./mvnw verify` en verde, checklist de la issue actualizado, `gh pr ready` e issue a
  `In review`. Después, para.
- Commits con Conventional Commits y el trailer `Co-Authored-By` de Claude.
- Código, identificadores y commits en inglés; issues, documentación y specs de OpenSpec en español.
- **Clean code: cuantos menos comentarios, mejor.** El código se explica con buenos nombres y funciones
  pequeñas. Solo se comenta el *porqué* que el código no puede expresar (una decisión no obvia, una limitación
  externa), nunca el *qué*. Nada de KDoc o JSDoc que repita la firma ni de código comentado.
- Las historias de usuario son solo funcionales: el detalle técnico va en las subtareas, nunca en la historia.

## Arquitectura

Maven multi-módulo, hexagonal con DDD. Las dependencias apuntan siempre hacia el dominio.

| Módulo | Contenido |
|---|---|
| `domain` | Entidades, value objects, factorías, eventos y `exceptions` (`ErrorCode`, `FunctionalException`). Sin Spring. |
| `application` | Casos de uso CQRS: `ports/input/commands/<caso>` y `ports/input/queries/<caso>` (Command o Query + `UseCase` + `Handler`), puertos de salida en `ports/output/<agregado>` y `readmodels`. Sin dependencias web. |
| `infrastructure/lessoner-postgresql` | Adaptadores de los puertos de salida: entidades `*Db`, mappers MapStruct, repositorios Spring Data y QueryDSL para búsquedas. |
| `api-rest` | Controladores que implementan las interfaces generadas desde `apis/openapi/lessoner/` (paquete `apigenerator`), sus mappers REST y `errors/GlobalExceptionHandler` (Problem Details). |
| `apis` | Contrato OpenAPI (API-first). Ver «Contrato de API» en CONTRIBUTING. |
| `boot` | `MainApplication`, seguridad, configuración y tests de integración (`*IT`, Testcontainers). |
| `ktlint-rules` | Reglas propias de ktlint (p. ej. acceder a las dependencias inyectadas con `this.`). |

Base de datos: el esquema lo gestiona Flyway (`db/migration` en `lessoner-postgresql`, nombres
`V<AAAAMMDDHHmm>__<descripcion>.sql`, ver README) y Hibernate solo valida. Los tests de integración van en `boot`,
se llaman `*IT` y usan `@IntegrationTest`, que comparte contexto y contenedor de PostgreSQL entre todos.

Convenciones de la plantilla: tests `given/when/then` con MockK e Instancio (los value objects con invariantes
tienen su `DomainGenerator`); los paquetes de puertos son `ports.input`/`ports.output`, no `in`/`out` (ktlint
no admite el `` `in` `` escapado).

## Comandos

- `./mvnw verify`: compila, tests unitarios y de integración (necesita Docker), Spotless/ktlint y JaCoCo.
- `./mvnw -pl ktlint-rules install -q && ./mvnw spotless:apply`: formatea el código. La regla propia de ktlint
  tiene que estar instalada para usar Spotless fuera del build completo.
- Arranque local: ver README.

## Trabajo en paralelo

Dos pasos, cada uno solo cuando el usuario lo pida explícitamente:

1. `/especificar-epica <nº>`: agentes `lessoner-spec-writer`, uno por historia, proponen con OpenSpec las subtareas
   y publican cada propuesta en su issue. El usuario aprueba pasándolas a `Ready`.
2. `/arrancar-ready`: las issues en `Ready` se reparten entre agentes `lessoner-worker`, cada uno en su worktree,
   que se orientan con OpenLore y parten de la propuesta aprobada.

Skills en `.claude/skills/`, agentes en `.claude/agents/`. Que haya issues en `To refinement` o en `Ready` no es
motivo para lanzarlas.

## OpenSpec

Para subtareas no triviales usa OpenSpec (`/opsx:propose`, `/opsx:apply`, `/opsx:archive`). El nombre del
change es `<nº>-<slug>`, igual que la rama. `/opsx:propose` solo planifica: impleméntalo después con
`/opsx:apply`.

<!-- BEGIN OPENLORE (managed — edits inside this block will be overwritten) -->
<!-- openlore-fingerprint: f5e6039ff6662e0c -->
This project uses OpenLore for persistent architectural memory.

Call `orient "<task description>"` (via the openlore MCP server, or
`npx openlore orient --json`) **before touching a module you have not yet read in
this session**, and when a task spans several modules. It returns the relevant
functions, callers, spec sections, and insertion points in one structural lookup
instead of file-by-file rediscovery.

Skip it for work you are already inside: repeated edits to a file you have read
this session do not need re-orientation. Reach for it again when the task moves
to unfamiliar code.

OpenLore prefixes tool responses with a brief, factual freshness note (the
Epistemic Lease) once your cached context has aged or the repo has moved since
your last `orient()`. It is informational — re-`orient()` if you are relying on
cached cross-module structure; otherwise carry on.

For the MCP setup, ensure `openlore mcp` is configured as an MCP server.
See https://github.com/clay-good/OpenLore for details.

Wired MCP surface: `substrate`. This guidance is written for that surface; re-run `openlore install --preset <name>` to change it and regenerate these instructions.
<!-- END OPENLORE -->

<!-- openlore-decisions-instructions -->
## Architectural decisions

When making a significant design choice, call `record_decision` **before** writing the code.

Significant choices: data structure, library/dependency, API contract, auth strategy,
module boundary, database schema, caching approach, error handling pattern.

```
record_decision({
  title: "Use JWTs for stateless auth",
  rationale: "Avoids session store in infra",
  consequences: "Tokens can't be revoked early",
  affectedFiles: ["src/auth/middleware.ts"],
  supersedes: "a1b2c3d4"  // 8-char ID of prior decision being reversed
})
```

Decisions are consolidated in the background immediately after `record_decision` is called — the pre-commit gate reads the already-consolidated store and adds no LLM latency.

**Performance note**: if you skip `record_decision`, the gate detects unrecorded source changes at commit time and triggers a slow LLM extraction on the *next* commit (~10-30s). Calling `record_decision` proactively keeps every commit instant.

## When git commit is blocked by the decisions gate

If `git commit` fails and the output is JSON with `"gated": true`, do NOT retry silently.
Check the `reason` field and act accordingly:

**`reason: "verified"` — decisions await review:**
Present each decision to the user:
> "The commit is blocked — I found N architectural decision(s) to validate:
> 1. **[id]** Title — rationale
Do you approve? (yes/no)"
For each approval call `approve_decision`, for rejections call `reject_decision`.
Then run `openlore decisions --sync` and retry `git commit`.

**`reason: "approved_not_synced"` — decisions approved but not written to specs:**
Run `openlore decisions --sync` then retry `git commit`. Do not skip this step.

**`reason: "drafts_pending_consolidation"` — drafts were recorded but not yet consolidated:**
Present to the user:
> "N decision draft(s) were recorded but never consolidated. Run consolidation now? (~10-30s)"
If yes: run `openlore decisions --consolidate --gate` and handle the result.
If no: retry with `git commit --no-verify` to skip the gate.

**`reason: "no_decisions_recorded"` — source files staged but nothing recorded:**
Present to the user:
> "Source files are staged but no architectural decisions were recorded. Run fallback extraction to check for undocumented decisions? (~10-30s)"
If yes: run `openlore decisions --consolidate --gate` and handle the result.
If no: retry with `git commit --no-verify` to skip the gate.
<!-- end-openlore-decisions-instructions -->
