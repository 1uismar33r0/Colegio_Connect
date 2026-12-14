# Run with pwsh -NoProfile -File scripts/testing/demo.ps1 from a clean RC checkout.
# Only the volume of this newly generated Compose project is disposable.
param([string]$ApplicationRoot = (Join-Path $PSScriptRoot '../..'))
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Resolve-Path -LiteralPath $ApplicationRoot).Path
$officeForm = Test-Path -LiteralPath 'frontend/src/pages/moderation/OfficeDirectory.tsx'
if (-not (Test-Path -LiteralPath 'compose.yaml') -or -not (Test-Path -LiteralPath 'frontend/src/pages/moderation/RoleManagement.tsx')) {
    throw 'Point ApplicationRoot at a Colegio Connect checkout with Accounts.'
}
$endpoint = docker context inspect --format '{{.Endpoints.docker.Host}}'
if ($LASTEXITCODE -or $env:DOCKER_HOST -or $endpoint -notmatch '^(npipe|unix)://') {
    throw 'Select a local Docker engine first.'
}
$project = 'cc-demo-' + [guid]::NewGuid().ToString('N')
$env:POSTGRES_DB = 'colegio_demo'
$env:POSTGRES_USER = 'demo'
$env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
$env:APP_BOOTSTRAP_ADMIN_EMAIL = 'rcmoderator@upr.edu'
$env:POSTGRES_PORT = '35432'
$env:FRONTEND_PORT = '35173'
$env:BACKEND_PORT = '38080'
$env:MAILPIT_SMTP_PORT = '31025'
$env:MAILPIT_UI_PORT = '38025'
$compose = @('compose','-f','compose.yaml','--env-file','.env.example','-p',$project)
function Invoke-DemoSql([string]$Statement) {
    $result = docker @compose exec -T postgres psql -XqAt -v ON_ERROR_STOP=1 -U demo -d colegio_demo -c $Statement
    if ($LASTEXITCODE) { throw 'Demo fixture check failed.' }
    return $result
}
Write-Host "Temporary project $project. Ending the demo removes its synthetic data."
try {
    docker @compose up --build -d --wait
    if ($LASTEXITCODE) { throw 'Demo startup failed. Check Docker and the demo ports.' }
    if ((Invoke-DemoSql 'SELECT count(*) FROM organizations') -ne '0') { throw 'Expected a fresh database.' }
    if ($officeForm) {
        Write-Host 'No fixtures. Use Moderation > Organizations to create Demo department after activation.'
    } else {
        Write-Host 'This revision lacks the creation form. Adding the synthetic Demo department.'
        Invoke-DemoSql "INSERT INTO organizations(name,org_type,approval_status) VALUES ('Demo department','UPRM_DEPARTMENT','APPROVED')"
    }
    Write-Host 'Register rcmoderator@upr.edu at http://localhost:35173/register and verify with http://localhost:38025.'
    do {
        $reply = Read-Host 'After verification press Enter to activate the moderator, or type stop to exit'
        if ($null -eq $reply -or $reply -eq 'stop') { return }
        $ready = Invoke-DemoSql "SELECT count(*) FROM users WHERE email='rcmoderator@upr.edu' AND email_verified"
    } until ($ready -eq '1')
    docker @compose restart backend
    if ($LASTEXITCODE) { throw 'Bootstrap restart failed.' }
    $health = $null
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 2
        try { $health = Invoke-RestMethod 'http://127.0.0.1:38080/actuator/health' -TimeoutSec 3 }
        catch { continue } # Connections can reset while the JVM starts.
        if ($health.status -eq 'UP') { break }
    }
    if ($health.status -ne 'UP' -or (Invoke-DemoSql "SELECT count(*) FROM role_assignments WHERE role='MODERATOR'") -ne '1') {
        throw 'Moderator activation could not be confirmed.'
    }
    Write-Host 'Sign in again at http://localhost:35173/login. Follow docs/release-checklist.md.'
    do { $reply = Read-Host 'Type stop to end this demo and remove its temporary database' } until ($null -eq $reply -or $reply -eq 'stop')
} finally {
    docker @compose down --volumes --rmi local
    if ($LASTEXITCODE) { Write-Warning "Check Docker for remaining resources for $project." }
}
