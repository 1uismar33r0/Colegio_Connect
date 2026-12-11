# Requires the packaged backend, frontend dependencies, Chrome, Docker, and playwright-core.
# Point PLAYWRIGHT_CORE at the installed module if it is outside Node's module path.
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$logs = Join-Path ([IO.Path]::GetTempPath()) ("colegio-moderation-" + [guid]::NewGuid())
New-Item -ItemType Directory -Path $logs | Out-Null
$env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
$db = docker run -d --rm --label colegio.test=issue39 -e POSTGRES_PASSWORD -p 127.0.0.1::5432 postgres:18.6
if ($LASTEXITCODE) { throw 'Disposable PostgreSQL did not start.' }
try {
    $env:MODERATION_TEST_CONTAINER = $db
    $dbEndpoint = docker port $db 5432/tcp
    $env:SPRING_DATASOURCE_URL = "jdbc:postgresql://$dbEndpoint/postgres"
    $env:SPRING_DATASOURCE_USERNAME = 'postgres'
    $env:SPRING_DATASOURCE_PASSWORD = $env:POSTGRES_PASSWORD
    $env:SERVER_ADDRESS = '127.0.0.1'
    $env:SERVER_PORT = '0'
    $env:APP_BOOTSTRAP_ADMIN_EMAIL = ''
    $env:APP_LISTINGS_CLOSE_CRON = '-'
    $jar = (Get-Item "$root/backend/target/colegio-connect-0.0.1-SNAPSHOT.jar").FullName
    $app = Start-Process "$env:JAVA_HOME/bin/java.exe" -ArgumentList '-jar',('"' + $jar + '"') -WorkingDirectory $root -WindowStyle Hidden -PassThru -RedirectStandardOutput "$logs/backend.log" -RedirectStandardError "$logs/backend.err"
    try {
        for ($i = 0; $i -lt 60; $i++) {
            if ($app.HasExited) {throw "Backend exited. See $logs"}
            $entry = Select-String 'Tomcat started on port (\d+)' "$logs/backend.log" | Select-Object -Last 1
            if ($entry) {break}
            Start-Sleep -Milliseconds 500
        }
        if (!$entry) {throw "Backend startup timed out. See $logs"}
        $env:VITE_API_TARGET = 'http://127.0.0.1:' + $entry.Matches[0].Groups[1].Value
        $socket = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0)
        $socket.Start()
        $port = $socket.LocalEndpoint.Port
        $socket.Stop()
        $env:MODERATION_UI_URL = "http://127.0.0.1:$port"
        $ui = Start-Process node -ArgumentList 'node_modules/vite/bin/vite.js','--host','127.0.0.1','--strictPort','--port',$port -WorkingDirectory "$root/frontend" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$logs/ui.log" -RedirectStandardError "$logs/ui.err"
        try {
            for ($i = 0; $i -lt 60; $i++) {
                if ($ui.HasExited) {throw "Vite exited. See $logs"}
                try {Invoke-WebRequest -UseBasicParsing "$env:MODERATION_UI_URL/api/auth/csrf" | Out-Null; break}
                catch {Start-Sleep -Milliseconds 500}
            }
            node "$PSScriptRoot/moderation-chrome.mjs"
            if ($LASTEXITCODE) {throw "Chrome verification failed. See $logs"}
        } finally {if (!$ui.HasExited) {Stop-Process -Id $ui.Id}}
    } finally {if (!$app.HasExited) {Stop-Process -Id $app.Id}}
} finally {docker stop $db | Out-Null}
