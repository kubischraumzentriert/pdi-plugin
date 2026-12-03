[CmdletBinding()]
param(
    [string]$PdiHome,
    [string]$PdiJavaHome,
    [string]$KettleHome,
    [string]$Endpoint
)

$ErrorActionPreference = 'Stop'
$repoDir = Split-Path -Parent $PSScriptRoot
$workspaceDir = Split-Path -Parent $repoDir

if (-not $PdiHome) { $PdiHome = $env:PDI_HOME }
if (-not $PdiHome) { $PdiHome = Join-Path $workspaceDir 'work\pdi-runtime\data-integration' }
if (-not $PdiJavaHome) { $PdiJavaHome = $env:PDI_JAVA_HOME }
if (-not $PdiJavaHome) { $PdiJavaHome = Join-Path $workspaceDir 'work\tools\java11' }
if (-not $KettleHome) { $KettleHome = $env:KETTLE_HOME }
if (-not $KettleHome) { $KettleHome = Join-Path $workspaceDir 'work\pdi-home' }
if (-not $Endpoint) { $Endpoint = $env:OPCUA_TEST_ENDPOINT }
if (-not $Endpoint) { $Endpoint = 'opc.tcp://127.0.0.1:4841/wii/' }

$pan = Join-Path $PdiHome 'pan.bat'
$java = Join-Path $PdiJavaHome 'bin\java.exe'
if (-not (Test-Path -LiteralPath $pan -PathType Leaf)) {
    throw "PDI Pan not found: $pan. Set PDI_HOME to the data-integration directory."
}
if (-not (Test-Path -LiteralPath $java -PathType Leaf)) {
    throw "JDK 11 not found under PDI_JAVA_HOME=$PdiJavaHome."
}

$env:PENTAHO_JAVA_HOME = [System.IO.Path]::GetFullPath($PdiJavaHome)
$env:KETTLE_HOME = [System.IO.Path]::GetFullPath($KettleHome)
$env:PENTAHO_METASTORE_FOLDER = Join-Path $env:KETTLE_HOME 'metastore'
New-Item -ItemType Directory -Force -Path $env:KETTLE_HOME, $env:PENTAHO_METASTORE_FOLDER | Out-Null

$testRoot = Join-Path $workspaceDir 'work\pdi-transformations'
New-Item -ItemType Directory -Force -Path $testRoot | Out-Null
$testDir = Join-Path $testRoot ('opcua-regression.' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testDir | Out-Null
$triggerKtr = Join-Path $repoDir 'src\test\resources\pdi\opcua-trigger-regression.ktr'
$pollingKtr = Join-Path $repoDir 'src\test\resources\pdi\opcua-polling-regression.ktr'
$dynamicKtr = Join-Path $repoDir 'src\test\resources\pdi\opcua-dynamic-input-regression.ktr'

function Start-PanCase {
    param(
        [string]$CaseName,
        [string]$Ktr,
        [string]$Count,
        [string]$Deadband,
        [string]$Interval,
        [string]$OutputBase
    )

    $log = Join-Path $testDir "$CaseName.log"
    $commandFile = Join-Path $testDir "$CaseName.cmd"
    $arguments = @(
        ('/file:"{0}"' -f $Ktr),
        '/level:Basic',
        ('"/param:OPCUA_TEST_COUNT={0}"' -f $Count),
        ('"/param:OPCUA_TEST_ENDPOINT={0}"' -f $Endpoint),
        ('"/param:OPCUA_TEST_DEADBAND={0}"' -f $Deadband),
        ('"/param:OPCUA_TEST_INTERVAL={0}"' -f $Interval),
        ('"/param:OPCUA_TEST_OUTPUT={0}"' -f $OutputBase)
    )
    $command = 'call "{0}" {1} > "{2}" 2>&1' -f $pan, ($arguments -join ' '), $log
    Set-Content -LiteralPath $commandFile -Value @('@echo off', $command, 'exit /b %ERRORLEVEL%') -Encoding Ascii

    $process = Start-Process -FilePath $env:ComSpec -ArgumentList @('/d', '/c', ('"{0}"' -f $commandFile)) `
        -PassThru -WindowStyle Hidden
    return @{ Process = $process; Log = $log; CommandFile = $commandFile }
}

function Stop-PanCase {
    param($Run)
    if (-not $Run.Process.HasExited) {
        $Run.Process.Kill($true)
        $Run.Process.WaitForExit()
    }
}

function Read-PanLog {
    param([string]$Path)
    if (Test-Path -LiteralPath $Path) { return Get-Content -LiteralPath $Path -Raw }
    return ''
}

function Assert-CaptureOutput {
    param(
        [string]$CaseName,
        [string]$OutputBase,
        [int]$ExpectedCycles,
        [bool]$CheckUniqueSequences
    )

    $csv = "$OutputBase.csv"
    if (-not (Test-Path -LiteralPath $csv -PathType Leaf)) {
        throw "Pan did not create the expected CSV for ${CaseName}: $csv"
    }
    $rows = @(Import-Csv -LiteralPath $csv -Delimiter ';')
    $expectedRows = $ExpectedCycles * 2
    if ($rows.Count -ne $expectedRows) {
        throw "${CaseName}: expected $expectedRows rows, found $($rows.Count)."
    }
    foreach ($row in $rows) {
        if ([string]::IsNullOrWhiteSpace($row.value_type)) {
            throw "${CaseName}: missing OPC UA value_type for $($row.node_id)."
        }
        if ([string]::IsNullOrWhiteSpace($row.value_native)) {
            throw "${CaseName}: missing value_native for $($row.node_id)."
        }
        if ([string]::IsNullOrWhiteSpace($row.source_time)) {
            throw "${CaseName}: missing typed source_time for $($row.node_id)."
        }
    }
    for ($cycle = 1; $cycle -le $ExpectedCycles; $cycle++) {
        $group = @($rows | Where-Object { $_.capture_id -eq [string]$cycle })
        if ($group.Count -ne 2 -or $group[0].node_id -ne 'Sequence' -or $group[1].node_id -ne 'AccelX') {
            throw "${CaseName}: capture_id $cycle did not contain Sequence and AccelX in order."
        }
    }
    if ($CheckUniqueSequences) {
        $sequences = @($rows | Where-Object { $_.node_id -eq 'Sequence' } | Select-Object -ExpandProperty value)
        if (@($sequences | Select-Object -Unique).Count -ne $ExpectedCycles) {
            throw "${CaseName}: trigger notification values were repeated: $($sequences -join ', ')"
        }
    }
}

function Invoke-PanFiniteCase {
    param(
        [string]$CaseName,
        [string]$Ktr,
        [int]$ExpectedCycles,
        [string]$CompletionMode,
        [int]$Count,
        [string]$Deadband,
        [int]$Interval = 100,
        [bool]$CheckUniqueSequences = $false
    )

    $outputBase = Join-Path $testDir $CaseName
    $run = Start-PanCase $CaseName $Ktr ([string]$Count) $Deadband ([string]$Interval) $outputBase
    if (-not $run.Process.WaitForExit(120000)) {
        Stop-PanCase $run
        throw "Pan regression case timed out: $CaseName`n$(Read-PanLog $run.Log)"
    }
    if ($run.Process.ExitCode -ne 0) {
        throw "Pan regression case failed: $CaseName (exit $($run.Process.ExitCode))`n$(Read-PanLog $run.Log)"
    }
    $expectedLog = "OPC UA read completed after $ExpectedCycles $CompletionMode"
    $caseLog = Read-PanLog $run.Log
    if ($caseLog.IndexOf($expectedLog, [StringComparison]::Ordinal) -lt 0) {
        throw "Expected completion count was not found for ${CaseName}.`n$(Read-PanLog $run.Log)"
    }
    if (-not $caseLog.Contains('batch read=false')) {
        throw "${CaseName}: legacy/default batch-read-off behavior was not reported.`n$caseLog"
    }
    Assert-CaptureOutput $CaseName $outputBase $ExpectedCycles $CheckUniqueSequences
    Write-Output "PASS ${CaseName}: $ExpectedCycles cycles, two rows per capture_id"
}

foreach ($requiredKtr in @($triggerKtr, $pollingKtr, $dynamicKtr)) {
    if (-not (Test-Path -LiteralPath $requiredKtr -PathType Leaf)) {
        throw "Regression KTR fixture is missing: $requiredKtr"
    }
}

Invoke-PanFiniteCase 'trigger-no-deadband' $triggerKtr 3 'trigger capture(s)' 3 '0'
Invoke-PanFiniteCase 'trigger-absolute-deadband' $triggerKtr 3 'trigger capture(s)' 3 '0.5'
Invoke-PanFiniteCase 'trigger-batched-5s' $triggerKtr 3 'trigger capture(s)' 3 '0' 5000 $true
Invoke-PanFiniteCase 'polling-regression' $pollingKtr 2 'poll cycle(s)' 2 '0'

$dynamicOutput = Join-Path $testDir 'dynamic-input'
$dynamicRun = Start-PanCase 'dynamic-input' $dynamicKtr '1' '0' '100' $dynamicOutput
if (-not $dynamicRun.Process.WaitForExit(120000)) {
    Stop-PanCase $dynamicRun
    throw "Pan regression case timed out: dynamic-input`n$(Read-PanLog $dynamicRun.Log)"
}
if ($dynamicRun.Process.ExitCode -ne 0) {
    throw "Pan regression case failed: dynamic-input (exit $($dynamicRun.Process.ExitCode))`n$(Read-PanLog $dynamicRun.Log)"
}
$dynamicLog = Read-PanLog $dynamicRun.Log
if (-not $dynamicLog.Contains('OPC UA dynamic input loaded 2 NodeId/namespace pair(s)') -or
    -not $dynamicLog.Contains('batch read=true') -or
    -not $dynamicLog.Contains('OPC UA read completed after 1 poll cycle(s)')) {
    throw "Dynamic OPC UA input did not load and complete as expected.`n$dynamicLog"
}
$dynamicRows = @(Import-Csv -LiteralPath "$dynamicOutput.csv" -Delimiter ';')
if ($dynamicRows.Count -ne 2) { throw "dynamic-input: expected two output rows, found $($dynamicRows.Count)." }
$expectedAssets = @{ Sequence = 'Remote-A'; AccelX = 'Remote-B' }
$expectedTypes = @{ Sequence = 'UInt64'; AccelX = 'Double' }
foreach ($row in $dynamicRows) {
    $node = $row.opcua_node_id
    if (-not $expectedAssets.ContainsKey($node) -or $row.asset -ne $expectedAssets[$node] -or
        $row.node_id -ne $node -or $row.namespace_uri -ne 'urn:raspberry:wii-remote-adapter' -or
        $row.opcua_value_type -ne $expectedTypes[$node] -or
        [string]::IsNullOrWhiteSpace($row.opcua_value_native) -or
        [string]::IsNullOrWhiteSpace($row.opcua_value_type) -or
        [string]::IsNullOrWhiteSpace($row.opcua_source_time) -or $row.opcua_capture_id -ne '1') {
        throw "dynamic-input: input context or typed OPC UA output is invalid for node '$node'."
    }
}
Write-Output 'PASS dynamic-input: resolved two NodeId/namespace pairs and preserved input context'

$unlimitedOutput = Join-Path $testDir 'trigger-unlimited'
$unlimited = Start-PanCase 'trigger-unlimited' $triggerKtr '0' '0' '100' $unlimitedOutput
try {
    $configured = $false
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        $logText = Read-PanLog $unlimited.Log
        if ($logText.Contains('effective passes=unlimited captures')) { $configured = $true; break }
        if ($unlimited.Process.HasExited) { break }
        Start-Sleep -Seconds 1
    }
    if (-not $configured) {
        throw "Pan did not load unlimited trigger count.`n$(Read-PanLog $unlimited.Log)"
    }
    Start-Sleep -Seconds 2
    $logText = Read-PanLog $unlimited.Log
    if ($logText.Contains('OPC UA read completed after') -or $unlimited.Process.HasExited) {
        throw "Unlimited trigger count completed before the test stopped Pan.`n$logText"
    }
} finally {
    Stop-PanCase $unlimited
}
Write-Output 'PASS trigger-unlimited: remained active until the regression stopped Pan'
Write-Output "Pan regression suite passed. Logs and CSVs: $testDir"
