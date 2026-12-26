## Context

- `./mvnw verify` ya genera un jar ejecutable, `boot/target/lessoner-boot-1.0-SNAPSHOT.jar` (unos 70 MB). No contiene código
  nativo: el mismo jar vale para Intel y ARM.
- La configuración ya sale de variables de entorno, Flyway migra al arrancar y `/actuator/health` es público.
- `SecurityConfig` y `application.yml` fuerzan `Secure` en las cookies, así que no dependen del protocolo de la petición.
- `ClassSessionsController` construye la cabecera `Location` con la dirección de la petición.
- La CI cancela la ejecución en curso cuando llega otra de la misma rama, también en `main`.

Prototipo probado en local (ARM) con la rama de reinalx/mic-lessoner#179 y un PostgreSQL vacío:

| Comprobación | Resultado |
|---|---|
| Arranque hasta `healthy` | 11-16 s, con las 19 migraciones |
| Usuario del proceso | `10001`, sin root |
| `users add` y `users list` dentro del contenedor | funcionan con el servidor en marcha |
| Construir para `amd64` desde ARM | sin emulación |
| `Location` entrando por HTTPS, sin y con `forward-headers-strategy: native` | `http://…` y `https://…` |

## Goals / Non-Goals

**Goals:**
- Publicar exactamente el jar que ha pasado los tests.
- Que una imagen que no arranca no se pueda publicar.

**Non-Goals:**
- Reducir la imagen al mínimo (distroless, `jlink` o nativa): ocupa unos 430 MB en disco y se descarga una vez.
- Versiones numeradas: por ahora, `latest` y el commit.

## Decisions

### 1. Imagen

`Dockerfile` en dos etapas sobre `eclipse-temurin:21-jre-alpine`, disponible para las dos arquitecturas y con `wget` para la
comprobación de salud:

```dockerfile
FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jre-alpine AS layers
WORKDIR /build
COPY boot/target/lessoner-boot-*.jar lessoner.jar
RUN java -Djarmode=tools -jar lessoner.jar extract --layers --destination extracted

FROM eclipse-temurin:21-jre-alpine
LABEL org.opencontainers.image.source=https://github.com/reinalx/mic-lessoner
WORKDIR /app
COPY --from=layers /build/extracted/dependencies/ ./
COPY --from=layers /build/extracted/snapshot-dependencies/ ./
COPY --from=layers /build/extracted/application/ ./
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s CMD wget -qO /dev/null http://127.0.0.1:8080/actuator/health
ENTRYPOINT ["java", "-jar", "lessoner.jar"]
```

- **El jar se copia, no se compila dentro.** Compilar en la imagen repetiría el build sin los tests, que necesitan Docker.
- **La etapa final no ejecuta nada (`RUN`)**, así que construir para la otra arquitectura no necesita emulación.
- **Por capas:** las dependencias van aparte del código, y actualizar descarga solo lo que cambia.
- **Sin opciones de memoria.** La JVM usa como mucho una cuarta parte de la memoria disponible para sus datos, razonable en
  una máquina compartida con PostgreSQL. Quien necesite otra cosa tiene `JAVA_TOOL_OPTIONS`.
- `.dockerignore` lo excluye todo menos el jar: nada del repo ni ningún `.env` puede acabar en la imagen.

Los usuarios se gestionan con el contenedor en marcha: `docker exec -it <contenedor> java -jar lessoner.jar users add ana`.

### 2. Detrás del proxy

`server.forward-headers-strategy: native`. Tomcat solo hace caso a `X-Forwarded-*` si la petición viene de una red privada,
como la de Docker.

Alternativa descartada: `framework`, que se fía de cualquier origen.

### 3. CI

Todo en `ci.yml`, para que publicar dependa de los tests con `needs`:

| Job | Cuándo | Qué hace |
|---|---|---|
| `verify` | siempre | Lo de hoy y guarda el jar como artefacto. |
| `image` | siempre, en `ubuntu-latest` y `ubuntu-24.04-arm` | Construye la imagen con ese jar y ejecuta `smoke-test.sh`. |
| `publish` | solo en `push` a `main` | Construye para las dos arquitecturas y publica `latest` y `${{ github.sha }}`. |

- `smoke-test.sh` arranca la imagen con un PostgreSQL vacío, espera a `healthy` y comprueba que el proceso no es root, que
  `/api/auth/me` responde `401`, que con `X-Forwarded-Proto: https` la respuesta lleva `Strict-Transport-Security` (Spring
  solo la añade si se sabe en HTTPS) y que `users add` crea un usuario.
- `publish` usa el `GITHUB_TOKEN` del propio workflow, con `packages: write` solo en ese job. No hay secretos nuevos.
- `cancel-in-progress` pasa a valer solo para las PRs. En `main` las ejecuciones van en fila: no se corta una publicación a
  medias ni `latest` retrocede a un commit anterior. Si se acumulan varios merges, GitHub solo conserva el último en espera,
  y algún commit intermedio puede quedarse sin imagen propia.

Alternativa descartada: un workflow aparte con `workflow_run`. Separa la publicación de los tests y es más difícil de seguir.

## Risks / Trade-offs

- [Hacer público el paquete es irreversible] → Lo hace el usuario a mano. La imagen solo lleva el jar,
  compilado de un repo que ya es público, y ningún secreto.
- [Los parches de Java y Alpine solo llegan con el siguiente merge] → Asumible mientras el backend no esté expuesto a internet.
- [La CI de cada PR tarda algo más, por construir y arrancar la imagen dos veces en paralelo] → Es lo que evita publicar una
  imagen rota en una de las dos arquitecturas.

## Migration Plan

1. Mergear. La CI publica la primera imagen, privada.
2. El usuario la hace pública en la configuración del paquete en GitHub.
3. Comprobar la descarga sin iniciar sesión.

Para volver atrás basta con usar la imagen de un commit anterior, salvo que haya migraciones nuevas: no se deshacen.

## Open Questions

Ninguna.
