# From a new pwsh process with Java 25, Docker, a packaged backend, frontend build and Chromium.
$ErrorActionPreference = 'Stop'
Set-Location (Resolve-Path (Join-Path $PSScriptRoot '../..'))
$jar = (Get-Item './backend/target/*-SNAPSHOT.jar').FullName
$env:SPRING_WEB_RESOURCES_STATIC_LOCATIONS = ([uri]((Resolve-Path frontend/dist).Path + '/')).AbsoluteUri
$env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = '0'
$env:APP_BOOTSTRAP_ADMIN_EMAIL = ''
$env:APP_MAIL_PROVIDER = 'smtp'
$env:SPRING_MAIL_HOST = '127.0.0.1'
$env:SPRING_APPLICATION_JSON = '{"spring":{"mail":{"properties":{"mail.smtp.localhost":"localhost","mail.host":"localhost"}}}}'
$logs = New-Item -ItemType Directory -Path (Join-Path $env:TEMP ("colegio-interest-" + [guid]::NewGuid()))
$db = docker run -d --rm --label colegio.test=sponsorship-rehearsal -e POSTGRES_PASSWORD -p 127.0.0.1::5432 postgres:18.6
if ($LASTEXITCODE) { throw 'Disposable PostgreSQL did not start.' }
try {
    $env:REHEARSAL_DB = $db
    $env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://' + (docker port $db 5432/tcp) + '/postgres'
    $env:SPRING_DATASOURCE_USERNAME = 'postgres'
    $env:SPRING_DATASOURCE_PASSWORD = $env:POSTGRES_PASSWORD
    $mail = docker run -d --rm -p 127.0.0.1::1025 -p 127.0.0.1::8025 axllent/mailpit:v1.31.5
    if ($LASTEXITCODE) { throw 'Disposable Mailpit did not start.' }
    try {
        $env:SPRING_MAIL_PORT = (docker port $mail 1025/tcp).Split(':')[-1]
        $env:LOCAL_MAIL_API = 'http://' + (docker port $mail 8025/tcp)
        $app = Start-Process "$env:JAVA_HOME/bin/java.exe" -ArgumentList '-jar',('"' + $jar + '"') -WindowStyle Hidden -PassThru -RedirectStandardOutput "$logs/backend.log" -RedirectStandardError "$logs/backend.err"
        try {
            for ($i=0; $i -lt 100; $i++) {
                if ($app.HasExited) { throw "Backend exited. See $logs" }
                $entry = Select-String 'Tomcat started on port (\d+)' "$logs/backend.log" | Select-Object -Last 1
                if ($entry) { break }
                Start-Sleep -Milliseconds 500
            }
            if (!$entry) { throw 'Backend startup timed out.' }
            $env:REHEARSAL_URL = 'http://127.0.0.1:' + $entry.Matches[0].Groups[1].Value
            node "$PSScriptRoot/sponsorship-chrome.mjs"
            if ($LASTEXITCODE) { throw 'Sponsorship rehearsal failed.' }
        } finally { if (!$app.HasExited) { Stop-Process -Id $app.Id } }
    } finally { docker stop $mail | Out-Null }
} finally { docker stop $db | Out-Null }
