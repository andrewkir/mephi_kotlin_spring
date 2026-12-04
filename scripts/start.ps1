param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to JDK 21 before starting.' }
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
if (-not (Test-Path -LiteralPath $java)) { throw "JDK not found: $java" }
if (-not $SkipBuild) {
    & (Join-Path $projectRoot 'gradlew.bat') -p $projectRoot bootJar
    if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
}
$runDir = Join-Path $projectRoot '.run'
New-Item -ItemType Directory -Force -Path $runDir | Out-Null
foreach ($module in @('eureka-server', 'hotel-service', 'booking-service', 'api-gateway')) {
    $pidFile = Join-Path $runDir "$module.pid"
    if (Test-Path -LiteralPath $pidFile) {
        $existing = Get-Process -Id ([int](Get-Content -LiteralPath $pidFile)) -ErrorAction SilentlyContinue
        if ($existing) { throw "$module is already running (PID $($existing.Id))" }
    }
    $jar = Join-Path $projectRoot "$module\build\libs\$module-1.0.0.jar"
    if (-not (Test-Path -LiteralPath $jar)) { throw "Jar missing: $jar" }
    $process = Start-Process -FilePath $java -ArgumentList @('-Xmx384m', '-jar', "`"$jar`"") -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $runDir "$module.log") -RedirectStandardError (Join-Path $runDir "$module.err.log")
    Set-Content -LiteralPath $pidFile -Value $process.Id
    Write-Host "Started $module (PID $($process.Id))"
}
Write-Host 'Logs: .run/*.log. Eureka discovery may take 30-60 seconds.'
Write-Host 'Gateway: http://localhost:8080; Eureka: http://localhost:8761'
