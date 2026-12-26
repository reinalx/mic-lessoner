## 1. Imagen

- [x] 1.1 `Dockerfile` y `.dockerignore`, como en el diseño.
- [x] 1.2 `server.forward-headers-strategy: native` en `application.yml`.
- [x] 1.3 `.github/scripts/smoke-test.sh`: arranque con PostgreSQL vacío, `healthy`, proceso sin root, `401` en
      `/api/auth/me`, `Strict-Transport-Security` con `X-Forwarded-Proto: https` y `users add`. Limpia sus contenedores
      también si falla.
- [x] 1.4 Comprobar que el script falla al quitar `forward-headers-strategy` y al cambiar el usuario a root.

## 2. CI

- [x] 2.1 `verify` guarda el jar como artefacto.
- [x] 2.2 Job `image` en `ubuntu-latest` y `ubuntu-24.04-arm`: construye con ese jar y ejecuta el script.
- [x] 2.3 Job `publish`, solo en `push` a `main` y con `needs: [verify, image]`: las dos arquitecturas, `latest` y el commit,
      con `packages: write` solo ahí.
- [x] 2.4 `cancel-in-progress` solo en PRs.

## 3. Documentación

- [x] 3.1 README: imagen, etiquetas, variables de entorno, comando `users` con `docker exec` y cómo construirla en local.

## 4. Comprobaciones

- [ ] 4.1 `./mvnw verify` en verde y los jobs `image` en verde en las dos arquitecturas.
- [x] 4.2 Arrancar la imagen con una copia de datos de una versión anterior: migra y los conserva.
- [x] 4.3 Parar PostgreSQL y comprobar que el contenedor pasa a `unhealthy`, y que se recupera al volver.

## 5. Tras el merge

- [ ] 5.1 El usuario hace público el paquete en GitHub (irreversible).
- [ ] 5.2 Descargar `latest` sin iniciar sesión, en Intel y en ARM, y comprobar que coincide con la etiqueta del commit.
