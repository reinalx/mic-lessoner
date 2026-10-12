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

El backend es *API-first*: la especificación OpenAPI se escribe antes que el código y vive en
`apis/openapi/<recurso>/`. Cada subtarea `[BE]` sube primero la spec de su historia, para que la `[FE]`
pueda avanzar en paralelo con mocks.
