---
name: arrancar-ready
description: Trabaja en paralelo, con varios agentes lessoner-worker, las issues de Lessoner que el usuario ha puesto en Ready. Úsala SOLO cuando el usuario lo pida explícitamente («arranca las Ready», /arrancar-ready); que haya issues en Ready no es motivo para lanzarla.
---

# Arrancar las issues en Ready

El usuario pone en `Ready` lo que quiere que se haga. Esta skill lo reparte entre agentes `lessoner-worker` que trabajan en paralelo, cada uno en su propio worktree, y deja una PR lista para revisión por issue. Nadie mergea: eso lo hace el usuario.

## 1. Lee el tablero

```bash
gh project item-list 4 --owner reinalx --limit 300 --format json \
  --jq '.items[] | select(.status == "Ready" and .content.type == "Issue")
        | {repo: .content.repository, number: .content.number, title: .content.title, labels}'
```

Para cada issue, sus dependencias abiertas:

```bash
gh api repos/<owner>/<repo>/issues/<nº>/dependencies/blocked_by \
  --jq '.[] | select(.state == "open") | "\(.repository_url | split("/")[-1])#\(.number)"'
```

Si no hay ninguna en `Ready`, dilo y para.

## 2. Haz el plan

- **Una issue, un agente.** Las `[BE]` y `[FE]` de una misma historia van en paralelo: dependen del diseño, no entre ellas.
- **Dependencias**:
  - Bloqueada por una issue cerrada o por nada → rama base `main`, primera tanda.
  - Bloqueada por otra issue de este lote → va apilada: su rama base es la rama de la dependencia, y se lanza en una tanda posterior, en cuanto exista la PR de la dependencia.
  - Bloqueada por una issue abierta que no está en `Ready` → no se lanza. Avisa al usuario.
- Comprueba que cada `[BE]` y `[FE]` tiene un comentario que empieza por `<!-- openspec-proposal` (lo deja `/especificar-epica`). Si no lo tiene, déjala fuera y avisa.
- Como mucho **4 agentes a la vez**. Si hay más, van por tandas.

Presenta el plan en una tabla: issue, repo, rama base, tanda y qué queda fuera y por qué. **Espera la confirmación del usuario** antes de lanzar nada.

## 3. Lanza los agentes

Por cada issue de la tanda, una llamada a la herramienta Agent en el mismo mensaje (así corren en paralelo):

- `subagent_type`: `lessoner-worker`
- `isolation`: `worktree`
- `run_in_background`: `true`
- `prompt`: repo y nº de issue, título, rama base, la PR sobre la que se apila (si aplica), la ruta absoluta de `spa-lessoner` (`/Users/reinaldo/Desktop/proyectos/lessoner/spa-lessoner`) para las `[FE]`, y el recordatorio de que se oriente con OpenLore y parta de la spec aprobada de OpenSpec.

Mientras trabajan, no esperes de forma activa: cada agente avisa al terminar. Cuando la PR de una dependencia ya existe, lanza las apiladas sobre ella.

## 4. Cierra

Cuando terminen todos, resume en una tabla:

- Issue, PR, rama base y estado (lista para revisión, bloqueada o fallida).
- Orden de merge: de abajo arriba en cada stack.
- Dudas o decisiones que los agentes hayan dejado para el usuario.

Limpia los worktrees de los agentes que hayan terminado con su PR subida. Después del merge de cada PR, el change de OpenSpec se archiva (`/opsx:archive`) en una tarea aparte; los agentes nunca lo archivan.
