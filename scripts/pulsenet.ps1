# Everyday commands for Windows PowerShell. Linux, macOS, WSL and Git Bash: scripts/pulsenet.sh
param(
    [Parameter(Position = 0)][string]$Command = 'help',
    [Parameter(Position = 1)][string]$ProfileName = ''
)
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

function Invoke-Tool {
    param([Parameter(Mandatory)][string]$Tool, [Parameter(ValueFromRemainingArguments)][string[]]$Arguments)
    & $Tool @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Tool $($Arguments -join ' ') failed with exit code $LASTEXITCODE" }
}

function New-Secret([int]$Bytes) {
    $buffer = New-Object byte[] $Bytes
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($buffer) } finally { $generator.Dispose() }
    [Convert]::ToBase64String($buffer)
}

$bench = @('compose', '-f', 'compose.yaml', '-f', 'benchmarks/compose.bench.yaml')

switch ($Command) {
    'setup' {
        if (Test-Path .env) {
            Write-Host '.env exists already and is left unchanged'
        }
        else {
            $text = Get-Content .env.example -Raw
            $text = $text -replace '(?m)^POSTGRES_PASSWORD=.*$', ('POSTGRES_PASSWORD=' + ((New-Secret 24) -replace '[+/=]', ''))
            $text = $text -replace '(?m)^JWT_SECRET=.*$', ('JWT_SECRET=' + (New-Secret 48))
            $text = $text -replace '(?m)^SEED_PASSWORD=.*$', 'SEED_PASSWORD=pulse-demo-2026'
            $text = $text -replace '(?m)^GRAFANA_PASSWORD=.*$', ('GRAFANA_PASSWORD=' + ((New-Secret 18) -replace '[+/=]', ''))
            [System.IO.File]::WriteAllText((Join-Path (Get-Location) '.env'), $text)
            Write-Host 'Created .env with random secrets'
            Write-Host 'If the database volume already exists with another password, keep using that password.'
        }
        Push-Location frontend
        try { Invoke-Tool npm ci } finally { Pop-Location }
    }
    'up' {
        Invoke-Tool docker compose up --build --detach --wait
        Write-Host 'PulseNet runs at http://localhost:3080'
    }
    'monitor' {
        Invoke-Tool docker compose --profile monitoring up --build --detach --wait
        Write-Host 'Grafana runs at http://localhost:3081'
    }
    'dev' {
        Invoke-Tool docker compose up --detach --wait postgres redis
        Write-Host @'
Database and cache are running. In two more terminals:

  cd backend
  $env:DB_URL='jdbc:postgresql://localhost:5439/pulsenet'; $env:DB_PASSWORD='<see .env, default: local-only>'
  $env:REDIS_PORT='6389'; $env:SEED_PROFILE='small'; $env:SEED_PASSWORD='pulse-demo-2026'
  .\mvnw.cmd spring-boot:run

  cd frontend
  npm run dev        # http://localhost:5173
'@
    }
    'migrate' { Invoke-Tool docker compose run --rm migrate }
    'seed' {
        if ($ProfileName -notin 'small', 'standard', 'benchmark') { throw 'Name a profile: small, standard or benchmark' }
        $env:SEED_PROFILE = $ProfileName
        try { Invoke-Tool docker compose up --detach --wait --wait-timeout 600 backend }
        finally { Remove-Item Env:SEED_PROFILE }
    }
    'test' {
        Push-Location backend
        try { Invoke-Tool .\mvnw.cmd -B verify } finally { Pop-Location }
        Push-Location frontend
        try {
            Invoke-Tool npm run lint
            Invoke-Tool npm run test:coverage
            Invoke-Tool npm run build
        }
        finally { Pop-Location }
    }
    'e2e' {
        Push-Location frontend
        try { Invoke-Tool npm run e2e } finally { Pop-Location }
    }
    'bench' {
        Invoke-Tool docker @bench up --detach --build --wait --wait-timeout 600 backend
        Invoke-Tool docker exec pulsenet-bench-postgres-1 psql -U pulsenet -q -c 'CREATE EXTENSION IF NOT EXISTS pg_stat_statements' -c 'VACUUM ANALYZE'
        Invoke-Tool node benchmarks/query-plans.mjs
        Invoke-Tool node benchmarks/run.mjs
        Invoke-Tool node benchmarks/report.mjs
        Invoke-Tool docker @bench stop
    }
    'report' { Invoke-Tool node benchmarks/report.mjs }
    'api-docs' { Invoke-Tool node scripts/export-docs.mjs }
    'down' { Invoke-Tool docker compose --profile monitoring down }
    default {
        Write-Host @'
Usage: .\scripts\pulsenet.ps1 <command>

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
'@
    }
}
