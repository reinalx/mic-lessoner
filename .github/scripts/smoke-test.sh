#!/usr/bin/env bash
set -euo pipefail

image=${1:?usage: smoke-test.sh <image>}
name=${SMOKE_NAME:-lessoner-smoke}-$$
app=$name-app
db=$name-db

cleanup() {
  status=$?
  [ "$status" -eq 0 ] || docker logs --tail 100 "$app" || true
  docker rm -fv "$app" "$db" >/dev/null 2>&1 || true
  docker network rm "$name" >/dev/null 2>&1 || true
}
trap cleanup EXIT

fail() {
  echo "smoke test failed: $1" >&2
  exit 1
}

docker network create "$name" >/dev/null
docker run -d --name "$db" --network "$name" \
  -e POSTGRES_DB=lessoner -e POSTGRES_USER=lessoner -e POSTGRES_PASSWORD=smoke-test \
  postgres:16 >/dev/null

# Over TCP: the temporary server of the image's init scripts only listens on the socket.
for _ in $(seq 60); do
  docker exec "$db" pg_isready -q -h 127.0.0.1 -U lessoner && break
  sleep 1
done

docker run -d --name "$app" --network "$name" -p 127.0.0.1::8080 \
  -e DB_URL="jdbc:postgresql://$db:5432/lessoner?currentSchema=lessoner" \
  -e DB_USERNAME=lessoner -e DB_PASSWORD=smoke-test \
  "$image" >/dev/null

health=starting
for _ in $(seq 120); do
  [ "$(docker inspect -f '{{.State.Running}}' "$app")" = true ] || fail "the container stopped"
  health=$(docker inspect -f '{{.State.Health.Status}}' "$app")
  [ "$health" = healthy ] && break
  sleep 1
done
[ "$health" = healthy ] || fail "not healthy, status is $health"

[ "$(docker exec "$app" stat -c %u /proc/1)" != 0 ] || fail "the process runs as root"

headers=$(curl -sS -D - -o /dev/null -H 'X-Forwarded-Proto: https' "http://$(docker port "$app" 8080/tcp)/api/auth/me")
grep -q '^HTTP/[0-9.]* 401' <<<"$headers" || fail "/api/auth/me did not answer 401"
grep -qi '^Strict-Transport-Security:' <<<"$headers" || fail "X-Forwarded-Proto is ignored"

docker exec -i "$app" java -jar lessoner.jar users add smoke <<<'smoke-test' || fail "users add failed"

echo "smoke test passed"
