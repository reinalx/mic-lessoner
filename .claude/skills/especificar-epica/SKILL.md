---
name: especificar-epica
description: Refina una épica de Lessoner con OpenSpec antes de pasar sus tareas a Ready - lanza un agente lessoner-spec-writer por historia para proponer las especificaciones de sus subtareas [BE] y [FE] y publicarlas en las issues para que el usuario las apruebe. Úsala solo cuando el usuario lo pida («especifica la épica #8», /especificar-epica 8).
---

# Especificar una épica

Paso previo a `/arrancar-ready`. A partir de una épica, cada historia en `To refinement` recibe en sus subtareas `[BE]` y `[FE]` una propuesta de OpenSpec, publicada como comentario. El usuario las revisa: pide cambios comentando o las aprueba pasando la subtarea a `Ready`. Aquí no se escribe código ni se mueve ninguna tarjeta.

## 1. Lee la épica

El argumento es el número de la épica en `reinalx/mic-lessoner`. Si no lo hay, pregunta cuál.

```bash
gh api repos/reinalx/mic-lessoner/issues/<épica>/sub_issues \
  --jq '.[] | select(.state == "open") | {number, title, labels: [.labels[].name]}'
```

Para cada historia (`user-story`): sus subtareas (`.../issues/<historia>/sub_issues`), el `Status` de cada una en el Project y si ya tienen comentario de propuesta:

```bash
gh project item-list 4 --owner reinalx --limit 300 --format json \
  --jq '.items[] | select(.content.type == "Issue") | {repo: .content.repository, number: .content.number, status}'
gh api repos/<owner>/<repo>/issues/<nº>/comments --jq '[.[] | select(.body | startswith("<!-- openspec-proposal"))] | length'
```

## 2. Haz el plan

- **Una historia, un agente**: así la propuesta `[BE]` y la `[FE]` comparten el mismo contrato de API.
- Se especifican las subtareas `[BE]` y `[FE]` en `To refinement`. Las que ya tienen propuesta solo se rehacen si el usuario ha comentado cambios después de ella.
- Historias cuyas dependencias *blocked by* aún no están especificadas: van en una tanda posterior, para que su propuesta pueda apoyarse en la de la dependencia.
- Como mucho **4 agentes a la vez**.

Presenta el plan en una tabla: historia, subtareas que se especifican, tanda y lo que queda fuera y por qué. **Espera la confirmación del usuario.**

## 3. Lanza los agentes

Por cada historia de la tanda, una llamada a la herramienta Agent en el mismo mensaje:

- `subagent_type`: `lessoner-spec-writer`
- `run_in_background`: `true`
- `prompt`: nº y título de la historia, nº de su épica, las subtareas a especificar con su repo, y, si es una revisión, qué cambios pidió el usuario.

Cada agente avisa al terminar. Cuando acabe una tanda, lanza la siguiente.

## 4. Cierra

Resume en una tabla: historia, subtareas con el enlace a su propuesta, preguntas abiertas (historias que el agente no pudo proponer y por qué).

Recuerda al usuario el siguiente paso: revisar las propuestas, comentar si quiere cambios (vuelve a lanzar esta skill para esa historia) o pasar a `Ready` las aprobadas, y después pedir `/arrancar-ready`.
