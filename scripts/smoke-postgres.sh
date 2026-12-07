#!/usr/bin/env bash
set -euo pipefail

# This script creates only disposable local Docker resources. It never reads DB_URL,
# DB_USERNAME or DB_PASSWORD from the environment and cannot connect to Neon.
network="frwss-ci-${GITHUB_RUN_ID:-$$}-${GITHUB_RUN_ATTEMPT:-1}"
db="${network}-db"
app="${network}-app"
cleanup() {
  local rc=$?
  if (( rc != 0 )); then
    docker logs --tail 120 "$app" 2>/dev/null || true
  fi
  docker rm -f "$app" "$db" >/dev/null 2>&1 || true
  docker network rm "$network" >/dev/null 2>&1 || true
  return "$rc"
}
trap cleanup EXIT

db_password=$(openssl rand -hex 24)
app_password=$(openssl rand -hex 24)
if [[ -n "${GITHUB_ACTIONS:-}" ]]; then
  echo "::add-mask::$db_password"
  echo "::add-mask::$app_password"
fi

docker network create "$network" >/dev/null
docker run -d --name "$db" --network "$network" --network-alias postgres \
  -e POSTGRES_USER=frwss_ci -e POSTGRES_DB=frwss_ci \
  -e POSTGRES_PASSWORD="$db_password" postgres:17-alpine >/dev/null

for attempt in {1..60}; do
  if docker exec "$db" pg_isready -U frwss_ci -d frwss_ci >/dev/null 2>&1; then break; fi
  sleep 2
done
docker exec "$db" pg_isready -U frwss_ci -d frwss_ci

sql() {
  docker exec -i "$db" psql -X -qAt -U frwss_ci -d frwss_ci -v ON_ERROR_STOP=1 "$@"
}

start_app() {
  local profile=$1
  local cpu=$2
  local demo_enabled=false
  if [[ "$profile" == prod ]]; then demo_enabled=true; fi
  docker run -d --name "$app" --network "$network" --memory=512m --memory-swap=512m --cpus="$cpu" \
    -p 127.0.0.1::8080 -e PORT=8080 -e SPRING_PROFILES_ACTIVE="$profile" -e SECURITY_ENABLED=true \
    -e FRWSS_DEMO_ENABLED="$demo_enabled" -e FRWSS_DEMO_EXPECTED_DB_HOST=postgres \
    -e DB_URL=jdbc:postgresql://postgres:5432/frwss_ci \
    -e DB_USERNAME=frwss_ci -e DB_PASSWORD="$db_password" frwss:ci >/dev/null
  export SMOKE_HTTP_PORT
  SMOKE_HTTP_PORT=$(docker port "$app" 8080/tcp | cut -d: -f2)
  for attempt in {1..180}; do
    if curl -fsS --max-time 5 "http://127.0.0.1:$SMOKE_HTTP_PORT/health" >/dev/null; then
      echo "Application ready: profile=$profile, cpu=$cpu, memory=512MiB"
      return 0
    fi
    if [[ "$(docker inspect -f '{{.State.Running}}' "$app")" != true ]]; then
      echo "Application exited before readiness" >&2
      return 1
    fi
    sleep 2
  done
  echo "Application readiness timed out" >&2
  return 1
}

schema_hash() {
  docker exec "$db" pg_dump --schema-only --no-owner --no-privileges -U frwss_ci frwss_ci \
    | sed '/^\\restrict /d; /^\\unrestrict /d' | sha256sum | cut -d' ' -f1
}

# Bootstrap an empty, disposable database with the development profile only.
start_app dev 1
for attempt in {1..30}; do
  if [[ "$(sql -c 'SELECT count(*) FROM users' 2>/dev/null || true)" == 4 ]]; then break; fi
  sleep 2
done
[[ "$(sql -c 'SELECT count(*) FROM users')" == 4 ]]
docker rm -f "$app" >/dev/null

# A unique synthetic administrator replaces the seeded administrator only in
# this disposable database. The missing original username also detects prod seeding.
sql -v pw="$app_password" <<'SQL'
CREATE EXTENSION IF NOT EXISTS pgcrypto;
UPDATE users SET username='ci-smoke-admin', password=crypt(:'pw', gen_salt('bf', 10)) WHERE user_id=1;
SQL
[[ "$(sql -c "SELECT count(*) FROM users WHERE username='ci-smoke-admin' AND enabled")" == 1 ]]
before_schema=$(schema_hash)
before_users=$(sql -c 'SELECT count(*) FROM users')

# Exercise the actual production profile with the Render Free resource envelope.
start_app prod 0.1
[[ "$(schema_hash)" == "$before_schema" ]]
for attempt in {1..30}; do
  if [[ "$(sql -c "SELECT count(*) FROM users WHERE username='demo'")" == 1 ]]; then break; fi
  sleep 2
done
[[ "$(sql -c 'SELECT count(*) FROM users')" == "$((before_users+1))" ]]
[[ "$(sql -c "SELECT count(*) FROM users WHERE username='ci-smoke-admin'")" == 1 ]]
[[ "$(sql -c "SELECT count(*) FROM users u JOIN user_roles ur USING(user_id) JOIN roles r USING(role_id) WHERE u.username='demo' AND r.name='ROLE_DEMO'")" == 1 ]]
echo 'Production startup preserved schema and evaluator accounts; provisioned one demo identity.'

SMOKE_USERNAME=ci-smoke-admin SMOKE_PASSWORD="$app_password" python3 scripts/smoke_http.py
[[ "$(sql -c "SELECT count(*) FROM receipts WHERE reference_no LIKE 'CI-SMOKE-%'")" == 100 ]]
[[ "$(sql -c "SELECT count(*) FROM accounting_records WHERE reference_no LIKE 'CI-SMOKE-%'")" == 100 ]]
[[ "$(sql -c "SELECT count(*) FROM reconciliation_results WHERE status='EXACT'")" == 100 ]]
audit_count=$(sql -c 'SELECT count(*) FROM audit_logs')
[[ "$audit_count" -gt 0 ]]
echo "Synthetic receipts: 100; accounting records: 100; exact reconciliation results: 100; audit rows: $audit_count"

measure_memory() {
  local peak
  peak=$(docker exec "$app" sh -c 'cat /sys/fs/cgroup/memory.peak 2>/dev/null || cat /sys/fs/cgroup/memory/memory.max_usage_in_bytes' 2>/dev/null)
  echo "Container peak memory bytes: $peak"
  [[ "$peak" =~ ^[0-9]+$ && "$peak" -le 536870912 ]]
  [[ "$(docker inspect -f '{{.State.OOMKilled}}' "$app")" == false ]]
  docker stats --no-stream --format 'Current container memory: {{.MemUsage}}' "$app"
}
measure_memory

# Restart against the same database and confirm previously committed state.
docker rm -f "$app" >/dev/null
start_app prod 0.1
[[ "$(schema_hash)" == "$before_schema" ]]
[[ "$(sql -c "SELECT count(*) FROM users WHERE username='demo'")" == 1 ]]
[[ "$(sql -c "SELECT count(*) FROM receipts WHERE reference_no LIKE 'CI-SMOKE-%'")" == 100 ]]
[[ "$(sql -c "SELECT count(*) FROM reconciliation_results WHERE status='EXACT'")" == 100 ]]
[[ "$(sql -c 'SELECT count(*) FROM audit_logs')" == "$audit_count" ]]
SMOKE_USERNAME=ci-smoke-admin SMOKE_PASSWORD="$app_password" python3 scripts/smoke_http.py --verify-only
measure_memory
echo 'PostgreSQL runtime smoke test passed: production startup, ingestion, reconciliation, reports, audit chain and restart.'
