# Run in a fresh PowerShell process at the repository root, with Docker, Node 22 and Java 21.
$ErrorActionPreference = 'Stop'
$env:MYSQL_PORT = '13309'
$env:REDIS_PORT = '16380'
$env:API_A_PORT = '9081'
$env:API_B_PORT = '9082'
$env:GATEWAY_PORT = '9080'
$env:BACKEND_BUILD_DIR = 'target-gate'
$env:MYSQL_DATABASE = 'gate_crash'
$env:MYSQL_APP_USER = 'gate_fixture'
$env:MYSQL_PASSWORD = [guid]::NewGuid().ToString('N')
$env:REDIS_PASSWORD = [guid]::NewGuid().ToString('N')
$env:COMPOSE_JWT_SECRET = [Convert]::ToBase64String([guid]::NewGuid().ToByteArray()+[guid]::NewGuid().ToByteArray())
$env:COMPOSE_ADMIN_EMAIL = [guid]::NewGuid().ToString('N')+'@example.org'
$env:COMPOSE_ADMIN_PASSWORD = [guid]::NewGuid().ToString('N')
$env:GATE_SCHEDULE = 'false'
$env:GATE_METRICS = 'true'
$env:SIMULATION_INTERVAL_MS = '2000'
$env:AI_MODE = 'MOCK'
$env:AI_EXTERNAL_ENABLED = 'false'
$stack = @('-p','krikbuzz-gate6-fault','-f','docker-compose.yml','-f','infra/compose-backend.yml',
           '-f','tests/ws/gate-stack.yml')
if (!(Test-Path 'backend/target-gate/test-classes/in/krikbuzz/live/realtime/CommitBarrier.class')) {
    throw 'Compile the test classes into target-gate first'
}
$running = docker compose @stack ps -q --status running
if ($LASTEXITCODE -ne 0 -or $running) { throw 'Expected an idle fault fixture' }

function Start-GateFixture {
    docker compose @stack up -d --build
    if ($LASTEXITCODE -ne 0) { throw 'Fixture startup failed' }
    foreach ($port in 9081,9082,9080) {
        $ready = $false
        for ($i=0; $i -lt 60; $i++) {
            try {
                $check = Invoke-RestMethod "http://127.0.0.1:$port/api/health" -TimeoutSec 2
                if ($check.status -eq 'ok') { $ready = $true; break }
            } catch { }
            Start-Sleep -Seconds 1
        }
        if (!$ready) { throw "Node unavailable on $port" }
    }
}

function Invoke-GateCheck {
    node @args
    if ($LASTEXITCODE -ne 0) { throw "Check failed: $($args[0])" }
}

try {
    Start-GateFixture
    Invoke-GateCheck tests/ws/crash.mjs
    $env:GATE_SCHEDULE = 'true'
    $env:SIMULATION_INTERVAL_MS = '350'
    # Both JVMs get new addresses on recreation. Restart the proxy to refresh upstream DNS.
    docker compose @stack stop gateway
    Start-GateFixture
    Invoke-GateCheck tests/ws/contracts.mjs
    Invoke-GateCheck tests/ws/replay.mjs
    Invoke-GateCheck tests/ws/recovery.mjs
    Invoke-GateCheck tests/ws/load.mjs 100 60 5
    Invoke-GateCheck tests/ws/load.mjs 200 60 5
    docker compose @stack stop redis
    if ($LASTEXITCODE -ne 0) { throw 'Redis did not stop' }
    try {
        Invoke-GateCheck tests/ws/load.mjs 50 30 3
    } finally {
        docker compose @stack start redis
    }
} finally {
    docker compose @stack stop
}
