param([string]$JarPath = 'target/live-0.0.1-SNAPSHOT.jar')
$ErrorActionPreference = 'Stop'
# Run from backend with JAVA_HOME set, Docker Compose available and the application JAR built.
$env:AI_MODE='MOCK'
$env:AI_EXTERNAL_ENABLED='false'
$env:SIMULATION_ENABLED='false'
$env:ADMIN_EMAIL='admin@example.org'
$env:ADMIN_PASSWORD=[guid]::NewGuid().ToString('N')
$env:MYSQL_PORT='13318'
$env:MYSQL_DATABASE='race_test'
$env:MYSQL_APP_USER='race_test'
$env:MYSQL_PASSWORD=[guid]::NewGuid().ToString('N')
$env:MYSQL_HOST='127.0.0.1'
$env:REDIS_HOST='127.0.0.1'
$env:REDIS_PORT='16388'
$env:REDIS_PASSWORD=[guid]::NewGuid().ToString('N')
$env:JWT_SECRET=[Convert]::ToBase64String([guid]::NewGuid().ToByteArray()+[guid]::NewGuid().ToByteArray())
$project = 'krikbuzz-race-test'
$overlay = @'
services:
  mysql:
    volumes: !override []
    tmpfs:
      - /var/lib/mysql
'@
$processes = @()
if (Get-NetTCPConnection -State Listen | Where-Object LocalPort -in 13318,16388,18092,18093) {
    throw 'A test port is already occupied'
}
try {
    $overlay | docker compose -p $project -f ../docker-compose.yml -f - --progress quiet up -d --wait
    if ($LASTEXITCODE) {throw 'Compose failed'}
    foreach ($port in 18092,18093) {
        $processes += Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -WindowStyle Hidden -PassThru -WorkingDirectory $PWD -ArgumentList @(
            '-Xmx256m','-jar',$JarPath,'--server.address=127.0.0.1',"--server.port=$port",'--app.jobs.enabled=false'
        )
    }
    foreach ($port in 18092,18093) {
        for ($i=0; $i -lt 90; $i++) {
            if ($processes | Where-Object HasExited) {throw 'Node exited early'}
            $reply=curl.exe -fs --max-time 1 "http://127.0.0.1:$port/api/health"
            if ($reply -eq '{"status":"ok"}') {break}
            Start-Sleep -Seconds 1
        }
        if ($i -eq 90) {throw 'Node readiness timed out'}
    }
    .\mvnw.cmd -B -ntp "-Dbuild.dir=target/identity" "-DpredictionRace=true" "-Dtest=TwoNodePredictionTest" test
    if ($LASTEXITCODE) {throw 'Race suite failed'}
} finally {
    foreach ($proc in $processes) {
        if (!$proc.HasExited) {Stop-Process -Id $proc.Id}
    }
    $overlay | docker compose -p $project -f ../docker-compose.yml -f - --progress quiet stop
}
