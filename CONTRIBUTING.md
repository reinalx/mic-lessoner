# Cómo contribuir a Lessoner

Lessoner son dos repositorios que se gestionan juntos en el Project
[Lessoner Project](https://github.com/users/reinalx/projects/4):

| Repo | Contenido |
|---|---|
| [`mic-lessoner`](https://github.com/reinalx/mic-lessoner) | Backend (Kotlin + Spring Boot). Repo principal: aquí viven épicas, historias y subtareas de diseño y backend. |
| [`spa-lessoner`](https://github.com/reinalx/spa-lessoner) | SPA (React + TypeScript). Aquí viven las subtareas de frontend. |

## Backlog

- **Épica** (`[EPIC]`, label `epic`): un hito; agrupa historias que entregan una funcionalidad grande.
- **Historia de usuario** (`[US]`, label `user-story`): puramente funcional. *Como / quiero / para* y criterios de aceptación. Nada técnico.
- **Subtarea** (label `subtask`): trabajo técnico concreto de una historia, enlazado como sub-issue:
  1. `[Diseño]` en Claude Design. Va primero; el enlace al diseño se añade a la subtarea y a la historia.
  2. `[BE]` (este repo) y `[FE]` (`spa-lessoner`). Bloqueadas por el diseño; se trabajan en paralelo.
- **Tarea** (`task`): trabajo técnico sin historia (fundaciones, infraestructura).

Las dependencias entre issues se marcan con la relación nativa *blocked by* de GitHub.

### Estados del Project

`Backlog` → `To refinement` → `Ready` → `In progress` → `In review` → `Done`.

## Flujo de trabajo: trunk-based development

`main` es la única rama troncal y siempre debe estar desplegable.

1. **Al empezar una issue**
   - Parte de `main` actualizada: `git switch main && git pull --rebase`.
   - Crea la rama `<tipo>/<nº>-<slug>`:
     - `<tipo>`: `feat`, `fix`, `chore`, `refactor`, `test` o `docs`.
     - `<nº>`: número de la issue en este repo.
     - `<slug>`: kebab-case, sin tildes, de 10 a 20 caracteres, sacado del título de la issue.
     - Ejemplo: `feat/26-registro-rapido`.
   - Sube la rama y abre una **PR en borrador** contra `main`:
     - Título: `#<nº> <Título corto>` (título corto de 10 a 20 caracteres). Ejemplo: `#26 Registro rápido`.
     - Cuerpo: empieza por `Closes #<nº>` (o `Closes reinalx/mic-lessoner#<nº>` si la issue está en el otro repo).
   - Mueve la issue a `In progress`.
2. **Mientras trabajas**
   - Commits pequeños con [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `chore:`, `refactor:`, `test:`, `docs:`).
   - Para traer cambios de `main`: `git fetch && git rebase origin/main` y `git push --force-with-lease`. No se usa `git merge`.
   - Ramas cortas: una issue, una rama, una PR.
3. **Al terminar**
   - `./mvnw verify` en verde.
   - Marca en la issue los puntos de la *definición de hecho* que se cumplen.
   - Pasa la PR a *ready for review* (`gh pr ready`) y la issue a `In review`.
4. **Revisión y merge**
   - **Toda PR la aprueba y la mergea un humano.** Nadie más mergea ni hace push directo a `main`.
   - Se recomienda *squash merge*, para que cada issue sea un único commit en `main`.

### Issues que dependen de otras sin mergear

Si una issue depende de otra cuya PR aún no está mergeada, su rama sale de la rama de la dependencia y su PR
apunta a ella (`gh pr create --base <rama-dependencia>`). Al mergear la PR base, GitHub reapunta la PR
dependiente a `main`.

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

1. La subtarea `[BE]` de una historia **empieza subiendo la spec** de sus endpoints (primer commit de la PR).
   En cuanto está en su rama, la `[FE]` puede trabajar en paralelo.
2. La SPA tiene una copia versionada del contrato agrupado en un solo fichero. La actualiza con un script que
   agrupa la spec de `mic-lessoner` (`@redocly/cli bundle`), genera los tipos (`openapi-typescript`) y sirve de
   base a los mocks (MSW). Así su CI no necesita acceso a este repo privado. Los detalles están en el README de
   `spa-lessoner`.
3. Si cambia el contrato de un endpoint que ya usa la SPA, la PR del backend lo indica y se crea o actualiza la
   `[FE]` correspondiente.
