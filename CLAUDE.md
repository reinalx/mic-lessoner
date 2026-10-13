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
- **Al empezar cualquier issue**, antes de escribir código:
  1. Rama `<tipo>/<nº>-<slug>` desde `main` actualizada (o desde la rama de la dependencia, ver CONTRIBUTING).
  2. Commit vacío `chore: start #<nº>`, push y PR draft `#<nº> <Título corto>` con `Closes #<nº>`.
  3. Issue a `In progress` en el Project.
- **Al terminar**: `./mvnw verify` en verde, checklist de la issue actualizado, `gh pr ready` e issue a
  `In review`. Después, para.
- Commits con Conventional Commits y el trailer `Co-Authored-By` de Claude.
- Código, identificadores y commits en inglés; issues, documentación y specs de OpenSpec en español.
- **Clean code: cuantos menos comentarios, mejor.** El código se explica con buenos nombres y funciones
  pequeñas. Solo se comenta el *porqué* que el código no puede expresar (una decisión no obvia, una limitación
  externa), nunca el *qué*. Nada de KDoc o JSDoc que repita la firma ni de código comentado.
- Las historias de usuario son solo funcionales: el detalle técnico va en las subtareas, nunca en la historia.

## OpenSpec

Para subtareas no triviales usa OpenSpec (`/opsx:propose`, `/opsx:apply`, `/opsx:archive`). El nombre del
change es `<nº>-<slug>`, igual que la rama. `/opsx:propose` solo planifica: impleméntalo después con
`/opsx:apply`.
