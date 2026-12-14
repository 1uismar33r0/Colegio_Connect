# From a new pwsh process with Java 25, Docker, a packaged backend, frontend build and Chromium.
param([switch]$Passive, [switch]$Publishing, [string]$ApplicationRoot)
$ErrorActionPreference = 'Stop'
Set-Location (Resolve-Path (Join-Path $PSScriptRoot '../..'))
if ($Publishing -and $Passive) { throw 'Passive checks need the complete rehearsal.' }
if ($ApplicationRoot) { Set-Location -LiteralPath $ApplicationRoot }
$env:REHEARSAL_MODE = if ($Publishing) { 'publishing' } else { 'sponsorship' }
$endpoint = docker context inspect --format '{{.Endpoints.docker.Host}}'
if ($LASTEXITCODE -or $env:DOCKER_HOST -or $endpoint -notmatch '^(npipe|unix)://') {
    throw 'A local Docker context is required.'
}
$jar = (Get-Item './backend/target/*-SNAPSHOT.jar').FullName
$env:SPRING_WEB_RESOURCES_STATIC_LOCATIONS = [uri]::new((Resolve-Path frontend/dist).Path + '/', [UriKind]::Absolute).AbsoluteUri
$env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = '0'
$env:APP_BOOTSTRAP_ADMIN_EMAIL = ''
$env:APP_MAIL_PROVIDER = 'smtp'
$env:SPRING_MAIL_HOST = '127.0.0.1'
$env:SPRING_APPLICATION_JSON = '{"spring":{"mail":{"properties":{"mail.smtp.localhost":"localhost","mail.host":"localhost"}}}}'
$logs = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ("colegio-interest-" + [guid]::NewGuid()))
$env:REHEARSAL_RECORDS = ''
if ($Passive) {
    $records = New-Item -ItemType Directory -Path (Join-Path $logs 'offline')
    $env:REHEARSAL_RECORDS = $records.FullName
    Write-Output "Sanitized records $records"
}
function Get-FixtureSummary {
    # Compare persisted data without printing rows or depending on physical order.
    $query = @'
SELECT format('SELECT %L, count(*), md5(string_agg(md5(row_to_json(t)::text), '''' ORDER BY md5(row_to_json(t)::text))) FROM public.%I t',tablename,tablename)
FROM pg_tables WHERE schemaname='public' ORDER BY tablename \gexec
'@
    $rows = $query | docker exec -i $db psql -XqAt -v ON_ERROR_STOP=1 -U postgres
    if ($LASTEXITCODE -or !$rows -or !($rows -match '^users\|[1-9]')) { throw 'Fixture snapshot failed.' }
    return ($rows -join "\n")
}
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
        $options = @{}
        if ($IsWindows) { $options.WindowStyle = 'Hidden' }
        $java = if ($IsWindows) { "$env:JAVA_HOME/bin/java.exe" } else { "$env:JAVA_HOME/bin/java" }
        foreach ($phase in 'backend','restart') {
            $app = Start-Process @options $java -ArgumentList '-jar',('"' + $jar + '"') -PassThru -RedirectStandardOutput "$logs/$phase.log" -RedirectStandardError "$logs/$phase.err"
            try {
                for ($i=0; $i -lt 240; $i++) {
                    if ($app.HasExited) { throw "Backend exited. See $logs" }
                    $entry = Select-String 'Tomcat started on port (\d+)' "$logs/$phase.log" | Select-Object -Last 1
                    if ($entry) { break }
                    Start-Sleep -Milliseconds 500
                }
                if (!$entry) { throw 'Backend startup timed out.' }
                $env:REHEARSAL_URL = 'http://127.0.0.1:' + $entry.Matches[0].Groups[1].Value
                $health = Invoke-RestMethod "$env:REHEARSAL_URL/actuator/health" -TimeoutSec 10 -MaximumRetryCount 5 -RetryIntervalSec 1
                if ($health.status -ne 'UP') { throw 'Health check failed.' }
                if ($phase -eq 'backend') {
                    node "$PSScriptRoot/sponsorship-chrome.mjs"
                    if ($LASTEXITCODE) { throw 'Sponsorship rehearsal failed.' }
                    $before = Get-FixtureSummary
                    $timer = [Diagnostics.Stopwatch]::StartNew()
                } else {
                    $timer.Stop()
                    if ($timer.Elapsed.TotalSeconds -gt 300 -or $before -cne (Get-FixtureSummary)) {
                        throw 'Restart exceeded five minutes or changed fixture data.'
                    }
                    Write-Output "PASS restart and row comparison in $($timer.Elapsed.TotalSeconds) seconds"
                }
                if (Select-String ' ERROR ' "$logs/$phase.log" -Quiet) { throw "Server error. See $logs" }
            } finally {
                if (!$app.HasExited) { Stop-Process -Id $app.Id; $app.WaitForExit() }
            }
        }
    } finally { docker stop $mail | Out-Null }
} finally { docker stop $db | Out-Null }

if ($Passive) {
    Copy-Item "$PSScriptRoot/zap-passive.yaml" $records
    if (!$IsWindows) { chmod 770 $records.FullName }
    $image = 'ghcr.io/zaproxy/zaproxy@sha256:d0fa70b1d435b883ed66ab97f8b50a5406dc75e9fbaeef80a8884293c8f9437c'
    # Limit concurrency for this small fixed import. Parallel runs missed control alerts.
    docker run --rm -e JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=1 --group-add $(if ($IsWindows) { "0" } else { id -g }) --network none --hostname localhost -v "$($records.FullName):/zap/wrk:rw" $image zap.sh -cmd -silent -autorun /zap/wrk/zap-passive.yaml
    if ($LASTEXITCODE -ne 0) { throw "Offline check exited $LASTEXITCODE" }
    $report = Get-Content (Join-Path $records 'results.json') -Raw | ConvertFrom-Json
    if (@($report.site).Count -ne 1 -or $report.site[0].'@name' -ne 'http://rehearsal.invalid' -or $null -eq $report.site[0].alerts) {
        throw 'Missing or unexpected offline report.'
    }
    # The SPA uses a readable CSRF cookie. Its expected alert and all four HTML
    # pages act as controls for this pinned scanner and fixed response set.
    $alerts = $report.site[0].alerts
    $cookie = $alerts | Where-Object pluginid -eq '10010'
    $shell = $alerts | Where-Object pluginid -eq '10109'
    if ($cookie.instances.param -notcontains 'XSRF-TOKEN' -or $shell.count -ne 4) {
        throw 'Incomplete passive analysis or changed fixture. Review the controls.'
    }
    foreach ($alert in $alerts) {
        Write-Output "ZAP $($alert.pluginid) $($alert.riskdesc) $($alert.alert) ($($alert.count))"
        if ($alert.riskcode -notmatch '^[0-2]$') { throw 'High or unknown risk requires review.' }
    }
}
