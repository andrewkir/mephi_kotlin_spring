$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $projectRoot '.run'
foreach ($module in @('api-gateway', 'booking-service', 'hotel-service', 'eureka-server')) {
    $pidFile = Join-Path $runDir "$module.pid"
    if (-not (Test-Path -LiteralPath $pidFile)) { continue }
    $servicePid = [int](Get-Content -LiteralPath $pidFile)
    $process = Get-CimInstance Win32_Process -Filter "ProcessId = $servicePid"
    $expectedJar = Join-Path $projectRoot "$module\build\libs\$module-1.0.0.jar"
    if ($process -and $process.CommandLine.Contains($expectedJar)) {
        Stop-Process -Id $servicePid -Force
        Write-Host "Stopped $module"
    } elseif ($process) { throw "PID $servicePid no longer belongs to $module; refusing to stop it." }
    Remove-Item -LiteralPath $pidFile
}
