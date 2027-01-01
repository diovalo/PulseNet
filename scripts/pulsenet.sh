#!/usr/bin/env bash
# Everyday commands for Linux, macOS, WSL and Git Bash. PowerShell users: scripts/pulsenet.ps1
set -euo pipefail
cd "$(dirname "$0")/.."

usage() {
  cat <<'TEXT'
Usage: scripts/pulsenet.sh <command>

  setup              create .env with random secrets and install frontend packages
  up                 build and start the application (http://localhost:3080)
  monitor            the same, with Prometheus and Grafana
  dev                database and cache in Docker; prints how to run backend and frontend locally
  migrate            apply database migrations without starting the application
  seed <profile>     generate demo data (small, standard, benchmark) in an empty database
  test               backend and frontend tests with coverage (needs Docker)
  e2e                end-to-end tests against the running application
  bench              load tests in an isolated environment, about 40 minutes
  report             rebuild the performance report from the stored results
  api-docs           export OpenAPI description, Postman collection and ER diagram
  down               stop everything and keep all data
TEXT
}

random() { node -e "console.log(require('crypto').randomBytes($1).toString('base64'))"; }

case "${1:-}" in
  setup)
    if [ -e .env ]; then
      echo ".env exists already and is left unchanged"
    else
      # Only letters and digits, because the values travel through URLs and shells.
      sed -e "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=$(random 24 | tr -d '+/=')|" \
        -e "s|^JWT_SECRET=.*|JWT_SECRET=$(random 48)|" \
        -e "s|^SEED_PASSWORD=.*|SEED_PASSWORD=pulse-demo-2026|" \
        -e "s|^GRAFANA_PASSWORD=.*|GRAFANA_PASSWORD=$(random 18 | tr -d '+/=')|" .env.example > .env
      echo "Created .env with random secrets"
      echo "If the database volume already exists with another password, keep using that password."
    fi
    (cd frontend && npm ci)
    ;;
  up) docker compose up --build --detach --wait && echo "PulseNet runs at http://localhost:${WEB_PORT:-3080}" ;;
  monitor) docker compose --profile monitoring up --build --detach --wait && echo "Grafana runs at http://localhost:${GRAFANA_PORT:-3081}" ;;
  dev)
    docker compose up --detach --wait postgres redis
    cat <<'TEXT'
Database and cache are running. In two more terminals:

  cd backend  && DB_URL=jdbc:postgresql://localhost:5439/pulsenet DB_PASSWORD=<see .env, default: local-only> \
                 REDIS_PORT=6389 SEED_PROFILE=small SEED_PASSWORD=pulse-demo-2026 sh ./mvnw spring-boot:run
  cd frontend && npm run dev        # http://localhost:5173
TEXT
    ;;
  migrate) docker compose run --rm migrate ;;
  seed)
    profile="${2:?Name a profile: small, standard or benchmark}"
    SEED_PROFILE="$profile" docker compose up --detach --wait --wait-timeout 600 backend
    docker compose logs backend --no-log-prefix | grep -oE 'Generated [A-Z]+ demo data in [0-9]+ ms|Demo data already present, nothing to do' | tail -1
    ;;
  test)
    (cd backend && sh ./mvnw -B verify)
    (cd frontend && npm run lint && npm run test:coverage && npm run build)
    echo "Coverage: backend/target/site/jacoco/index.html and frontend/coverage"
    ;;
  e2e) (cd frontend && npm run e2e) ;;
  bench)
    docker compose -f compose.yaml -f benchmarks/compose.bench.yaml up --detach --build --wait --wait-timeout 600 backend
    docker exec pulsenet-bench-postgres-1 psql -U pulsenet -q \
      -c "CREATE EXTENSION IF NOT EXISTS pg_stat_statements" -c "VACUUM ANALYZE"
    node benchmarks/query-plans.mjs
    node benchmarks/run.mjs
    node benchmarks/report.mjs
    docker compose -f compose.yaml -f benchmarks/compose.bench.yaml stop
    ;;
  report) node benchmarks/report.mjs ;;
  api-docs) node scripts/export-docs.mjs ;;
  down) docker compose --profile monitoring down ;;
  *) usage; [ -z "${1:-}" ] || exit 2 ;;
esac
