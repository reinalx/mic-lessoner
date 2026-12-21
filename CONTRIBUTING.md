# Cómo contribuir a Lessoner

Lessoner son dos repositorios que se gestionan juntos en el Project
[Lessoner Project](https://github.com/users/reinalx/projects/4):

| Repo | Contenido |
|---|---|
| [`mic-lessoner`](https://github.com/reinalx/mic-lessoner) | Backend (Kotlin + Spring Boot). Repo principal: aquí viven épicas, historias, diseños y subtareas de backend. |
| [`spa-lessoner`](https://github.com/reinalx/spa-lessoner) | SPA (React + TypeScript). Aquí viven las subtareas de frontend. |

## Backlog

- **Épica** (`[EPIC]`, label `epic`): un hito; agrupa historias que entregan una funcionalidad grande.
- **Historia de usuario** (`[US]`, label `user-story`): puramente funcional. *Como / quiero / para* y criterios de aceptación. Nada técnico.
- **Diseño** (`[Diseño]`, label `design`): las pantallas de una historia en Claude Design. Va primero: la historia
  y sus subtareas están bloqueadas por él (*blocked by*). No es sub-issue de nada, para que no cuente en el estado
  de la historia (ver «Estado de las issues padre»). El enlace al diseño se añade en el diseño y en la historia; al
  aprobarlo el usuario, se cierra.
- **Subtarea** (label `subtask`): trabajo técnico concreto de una historia, enlazado como sub-issue: `[BE]` (este
  repo) y `[FE]` (`spa-lessoner`). Bloqueadas por el diseño de su historia; se trabajan en paralelo.
- **Tarea** (`task`): trabajo técnico sin historia (fundaciones, infraestructura).

Las dependencias entre issues se marcan con la relación nativa *blocked by* de GitHub.

| Relación | Cómo se enlaza |
|---|---|
| Historia → épica | Sub-issue de la épica. |
| `[BE]` / `[FE]` → historia | Sub-issue de la historia. |
| `[Diseño]` → historia | La historia, su `[BE]` y su `[FE]`, *blocked by* el diseño. |

### Estados del Project

Cada issue tiene un `Status` en el Project. Trabajamos un humano (el usuario) y Claude: el usuario decide qué
entra y aprueba; Claude especifica e implementa lo que se le manda.

| Columna | Qué significa | Quién mueve la tarjeta aquí |
|---|---|---|
| `Backlog` | Fuera del alcance actual (p. ej. la épica futura de diccionario). | El usuario. |
| `To refinement` | Dentro del alcance, pero el usuario aún no la ha aprobado: falta especificarla o revisar su especificación. | Quien crea la issue, o el usuario al sacarla de `Backlog`. |
| `Ready` | Lista para empezar: tiene su especificación y el usuario la ha aprobado. | Solo el usuario. |
| `In progress` | En curso: tiene rama y PR en borrador. | Automático al abrir la PR en borrador (workflow *Project status*). |
| `In review` | Terminada: la PR está lista y espera la revisión del usuario. Aprobada, la mergea él. | Automático al pasar la PR a *ready for review* (workflow *Project status*). |
| `Done` | Issue cerrada, normalmente porque su PR ha llegado a `main`. | Automático: workflows *Item closed* y *Pull request merged* del Project. |

#### Estado de las issues padre

Una issue con sub-issues (historia o épica) no se mueve a mano: su estado sale del de sus hijas.

| Estado de las hijas | Estado del padre |
|---|---|
| Todas en `Ready` (o más allá) y ninguna ha empezado | `Ready` |
| Alguna ha empezado (`In progress`, o ya en `In review` o `Done`) y no todas están en `In review` | `In progress` |
| Todas en `In review` o `Done` | `In review` |
| Todas en `Done` | `Done` (y se cierra) |
| Alguna sin aprobar (`Backlog` o `To refinement`) y ninguna ha empezado | la menos avanzada de ellas |

Así, con cuatro subtareas en `Done` y una en `In progress`, la historia está en `In progress`; cuando esa pasa a
`In review`, la historia también. Si se reabre una hija, el padre vuelve atrás y se reabre. Sube en cadena:
subtarea → historia → épica.

- El diseño no es hija de la historia, así que no cuenta: una historia con el diseño cerrado y su `[BE]` y su
  `[FE]` sin aprobar sigue en `To refinement`; pasa a `Ready` cuando se aprueban las dos y a `In progress` cuando
  arranca alguna.
- Una hija cerrada cuenta como `Done`; una cerrada como *not planned* o fuera del tablero no cuenta.
- Lo recalcula el workflow *Project status* cada vez que cambia una hija: al mover las issues de una PR y al cerrarse
  o reabrirse una issue, en los dos repos.
- Un Project de usuario no avisa de los cambios hechos a mano en el tablero. Tras mover una issue a mano, se lanza
  el recálculo: `gh workflow run project-status.yml -R reinalx/<repo> -f issue=<nº>` (la hija o el propio padre).
- Un cambio manual del padre se respeta hasta que vuelve a cambiar alguna de sus hijas.

#### De `To refinement` a `Ready`: especificación con OpenSpec

1. `/especificar-historias <nº> [<nº>…]`, desde una sesión abierta en
   [`ops-lessoner`](https://github.com/reinalx/ops-lessoner), acuerda con el usuario qué hace cada historia y su
   diseño. Después, un agente por historia propone con OpenSpec sus subtareas `[BE]` y `[FE]` (el change se llama
   `<nº>-<slug>`, como la rama), con el mismo contrato de API. Si queda una duda que cambia el comportamiento, se
   pregunta al usuario antes de proponer. Todavía no hay rama ni PR.
2. Cada propuesta se publica como comentario en su subtarea (marcador `<!-- openspec-proposal: … -->`): resumen de
   *proposal*, *design* y *tasks*, y los ficheros completos del change.
3. El usuario la revisa en la issue: pide cambios en comentarios (se vuelve a lanzar la skill para esa historia) o
   la aprueba, y solo entonces pasa a `Ready`.
4. Al empezarla (`/arrancar-ready`, también de `ops-lessoner`), los ficheros del change aprobado
   (`openspec/changes/<nº>-<slug>/`) son el primer commit de la PR tras `chore: start #<nº>`, copiados tal cual del
   comentario.

## Flujo de trabajo: trunk-based development

`main` es la única rama troncal y siempre debe estar desplegable.

1. **Al empezar una issue** (en `Ready`)
   - Parte de `main` actualizada (`git switch main && git pull --rebase`) o, si va apilada, de la rama anterior del
     stack (ver «PRs apiladas»).
   - Crea la rama `<tipo>/<nº>-<slug>`:
     - `<tipo>`: `feat`, `fix`, `chore`, `refactor`, `test` o `docs`.
     - `<nº>`: número de la issue en este repo.
     - `<slug>`: kebab-case, sin tildes, de 10 a 20 caracteres, sacado del título de la issue.
     - Ejemplo: `feat/26-registro-rapido`.
   - Sube la rama y abre una **PR en borrador** contra `main` (o contra la rama anterior del stack):
     - Título: `#<nº> <Título corto>` (título corto de 10 a 20 caracteres). Ejemplo: `#26 Registro rápido`.
     - Cuerpo: empieza por `Closes #<nº>` (o `Closes reinalx/mic-lessoner#<nº>` si la issue está en el otro repo).
   - Mueve la issue a `In progress`.
2. **Mientras trabajas**
   - Commits pequeños con [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `chore:`, `refactor:`, `test:`, `docs:`).
   - Para traer cambios de `main`: `git fetch && git rebase origin/main` y `git push --force-with-lease`. En una rama
     apilada, se rebasa sobre la rama anterior del stack. No se usa `git merge`.
   - Ramas cortas: por defecto, una issue, una rama, una PR (ver «Cómo agrupar»).
3. **Al terminar**
   - `./mvnw verify` en verde.
   - Marca en la issue los puntos de la *definición de hecho* que se cumplen.
   - Pasa la PR a *ready for review* (`gh pr ready`) y la issue a `In review`.
4. **Revisión y merge**
   - **Toda PR la aprueba y la mergea un humano.** Nadie más mergea ni hace push directo a `main`.
   - Se recomienda *squash merge*, para que cada issue sea un único commit en `main`.
   - Las PRs apiladas se mergean de abajo arriba (ver «PRs apiladas»).

### PRs apiladas

No se espera a que se revise y se mergee una PR para seguir trabajando: el trabajo siguiente se apila encima, en
un *stack* de PRs. Así el usuario revisa mientras Claude avanza, y varias issues progresan en paralelo.

- **Cuándo apilar.** Cuando el trabajo nuevo necesita algo de una PR aún sin mergear (su código, la spec de la
  API, un fichero que también toca) o continúa la misma historia. Lo que no depende de ninguna PR abierta sale
  de `main` y empieza su propio stack. Cada repo tiene sus stacks: las `[FE]` se apilan en `spa-lessoner`.
- **Cómo agrupar.** Por defecto, una subtarea (o tarea) es una PR. Cada PR tiene que tener sentido por sí sola y
  poder revisarse de una sentada: ni una PR por método o por fichero, ni una que lo haga todo.
  - Una subtarea grande se parte en varias PRs apiladas por pasos con sentido propio (p. ej. dominio y casos de
    uso; después, persistencia y API). Solo la última lleva `Closes #<nº>`; las anteriores, `Part of #<nº>`.
  - Dos subtareas pequeñas y muy ligadas pueden compartir PR, con un `Closes` por issue.
- **Cómo crear la PR apilada.** La rama sale de la rama anterior del stack y la PR apunta a ella:
  ```
  git fetch
  git switch -c <tipo>/<nº>-<slug> --no-track origin/<rama-anterior>
  git commit --allow-empty -m "chore: start #<nº>"
  git push -u origin HEAD
  gh pr create --draft --base <rama-anterior> --title "#<nº> <Título corto>"
  ```
  El cuerpo empieza por `Closes #<nº>` y, a continuación, `PR apilada sobre #<PR anterior> (<rama-anterior>).`
- **Si cambia una PR de abajo** (p. ej. por la revisión), las de encima se rebasan sobre ella
  (`git rebase origin/<rama-anterior>`) y se suben con `git push --force-with-lease`.
- **Cuando se mergea (squash) la PR de abajo:**
  1. Se borra su rama: automático si el repo tiene activado *Automatically delete head branches*; si no, con el
     botón *Delete branch* de la PR. Al borrarla, GitHub reapunta a `main` la PR de encima; si no se borra, hay
     que cambiarle la base a mano.
  2. El squash crea un commit nuevo en `main`, así que la rama de encima aún arrastra los commits originales de
     la PR mergeada. Se quitan rebasando sobre `main`:
     ```
     git fetch && git rebase --onto origin/main <rama-base-antigua> <rama>
     git push --force-with-lease
     ```
     `<rama-base-antigua>` es la rama de la PR mergeada (su copia `origin/…` sigue en local mientras no hagas
     `git fetch --prune`). Si hay más PRs encima, pasa como `<rama>` la cima del stack y añade `--update-refs`:
     se mueven también las ramas intermedias, y luego se suben todas con `--force-with-lease`.
  3. Se mergea de abajo arriba: una PR solo se mergea cuando ya apunta a `main`. Una PR apilada nunca se mergea
     en su rama base.
- **`Closes #<nº>` solo actúa en `main`.** GitHub solo enlaza y cierra la issue cuando la PR se mergea en la rama
  por defecto. Mientras una PR apunta a otra rama, su issue no aparece enlazada ni se cierra: se cierra (y pasa a
  `Done`) cuando la PR, ya reapuntada a `main`, se mergea.

## Contrato de API

El backend es *API-first*: la especificación OpenAPI se escribe antes que el código, y el backend genera a partir
de ella las interfaces de los controladores y los DTO (`api-rest`, paquete `apigenerator`).

### Dónde vive

Una única API en `apis/openapi/lessoner/`, con la estructura de la plantilla:

```
apis/openapi/lessoner/
├── openapi-rest.yml              # raíz: info, servers, tags y paths (cada path apunta a su fichero)
├── metadata.yml
└── v1/
    ├── services/<recurso>/       # un fichero por path: entries.yml, entries-detail.yml…
    └── components/
        ├── <recurso>/components.yml   # schemas del recurso
        └── errors/components.yml      # Problem y respuestas de error comunes
```

Recursos previstos: `auth`, `entries`, `class-sessions`, `tags` y `metrics`. Base path: `/api`.

### Convenciones

- Un *tag* por recurso (genera una interfaz por tag: `EntriesApi`, `ClassSessionsApi`…) y `operationId` en
  camelCase en inglés.
- Errores siempre con **Problem Details** (RFC 9457, `application/problem+json`): usa las respuestas de
  `errors/components.yml` (`BadRequest`, `Unauthorized`, `NotFound`, `Conflict`, `InternalServerError`). El campo
  `code` lleva el `ErrorCode` del dominio y `errors` los campos que no validan.
- Las restricciones (`required`, `minLength`, `maximum`…) se declaran en la spec: el backend las valida con Bean
  Validation sobre los DTO generados y la SPA puede reutilizarlas.

### Flujo con la SPA

1. La subtarea `[BE]` de una historia **empieza subiendo la spec** de sus endpoints (primer commit de la PR tras el
   change de OpenSpec). En cuanto está en su rama, la `[FE]` puede trabajar en paralelo.
2. La SPA tiene una copia versionada del contrato agrupado en un solo fichero. La actualiza con un script que
   agrupa la spec de `mic-lessoner` (`@redocly/cli bundle`), genera los tipos (`openapi-typescript`) y sirve de
   base a los mocks (MSW). Así su CI no necesita acceso a este repo privado. Los detalles están en el README de
   `spa-lessoner`.
3. Si cambia el contrato de un endpoint que ya usa la SPA, la PR del backend lo indica y se crea o actualiza la
   `[FE]` correspondiente.
