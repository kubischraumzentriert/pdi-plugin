[CmdletBinding()]
param(
    [string]$PdiHome,
    [string]$PdiJavaHome,
    [string]$Endpoint,
    [string]$Password
)

$ErrorActionPreference = 'Stop'
$repoDir = Split-Path -Parent $PSScriptRoot
$workspaceDir = Split-Path -Parent (Split-Path -Parent $repoDir)
if (-not $PdiHome) { $PdiHome = $env:PDI_HOME }
if (-not $PdiHome) { $PdiHome = Join-Path $workspaceDir 'work\pdi-runtime\data-integration' }
if (-not $PdiJavaHome) { $PdiJavaHome = $env:PDI_JAVA_HOME }
if (-not $PdiJavaHome) { $PdiJavaHome = Join-Path $workspaceDir 'work\tools\java11' }
if (-not $Endpoint) { $Endpoint = $env:OPCUA_TEST_ENDPOINT }
if (-not $Endpoint) { $Endpoint = 'opc.tcp://127.0.0.1:4842/wii/' }
if (-not $Password) { $Password = $env:OPCUA_TEST_PASSWORD }
if ([string]::IsNullOrEmpty($Password)) {
    throw 'Set OPCUA_TEST_PASSWORD for the secure write-test simulator.'
}

$PdiHome = [System.IO.Path]::GetFullPath($PdiHome)
$PdiJavaHome = [System.IO.Path]::GetFullPath($PdiJavaHome)
$pan = Join-Path $PdiHome 'pan.bat'
$java = Join-Path $PdiJavaHome 'bin\java.exe'
if (-not (Test-Path -LiteralPath $pan -PathType Leaf)) { throw "PDI Pan not found: $pan" }
if (-not (Test-Path -LiteralPath $java -PathType Leaf)) { throw "JDK 11 not found under PDI_JAVA_HOME=$PdiJavaHome" }

$previousPentahoJavaHome = $env:PENTAHO_JAVA_HOME
$previousKettleHome = $env:KETTLE_HOME
$previousMetastoreFolder = $env:PENTAHO_METASTORE_FOLDER
$env:PENTAHO_JAVA_HOME = $PdiJavaHome
$testRoot = Join-Path $workspaceDir 'work\pdi-transformations'
New-Item -ItemType Directory -Force -Path $testRoot | Out-Null
$testDir = Join-Path $testRoot ('opcua-write-regression.' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testDir | Out-Null
$KettleHome = Join-Path $testDir 'kettle-home'
$env:KETTLE_HOME = $KettleHome
$env:PENTAHO_METASTORE_FOLDER = Join-Path $KettleHome 'metastore'
New-Item -ItemType Directory -Force -Path (Join-Path $KettleHome '.kettle'), $env:PENTAHO_METASTORE_FOLDER | Out-Null
$propertiesPassword = [System.Text.StringBuilder]::new()
foreach ($character in $Password.ToCharArray()) {
    $code = [int]$character
    if ($character -eq '\') { [void]$propertiesPassword.Append('\\') }
    elseif ($character -eq ':' -or $character -eq '=' -or $character -eq '#' -or $character -eq '!' -or $character -eq ' ') {
        [void]$propertiesPassword.Append('\').Append($character)
    } elseif ($code -lt 0x20 -or $code -gt 0x7e) {
        [void]$propertiesPassword.Append(('\u{0:X4}' -f $code))
    } else { [void]$propertiesPassword.Append($character) }
}
$propertiesFile = Join-Path $KettleHome '.kettle\kettle.properties'
Set-Content -LiteralPath $propertiesFile -Value "OPCUA_TEST_PASSWORD=$($propertiesPassword.ToString())" -Encoding Ascii
Remove-Item Env:OPCUA_TEST_PASSWORD -ErrorAction SilentlyContinue
$Password = $null
$propertiesPassword.Clear() | Out-Null
$env:PENTAHO_METASTORE_FOLDER = Join-Path $KettleHome 'metastore'
$previousJavaOptions = $env:PENTAHO_DI_JAVA_OPTIONS
$env:PENTAHO_DI_JAVA_OPTIONS = '-Xms1024m -Xmx2048m -Duser.home=' + $KettleHome
$ktr = Join-Path $repoDir 'src\test\resources\pdi\opcua-write-regression.ktr'
$staticKtr = Join-Path $repoDir 'src\test\resources\pdi\opcua-write-static-regression.ktr'
$outputBase = Join-Path $testDir 'write-readback'
$writeOutputBase = Join-Path $testDir 'write-status'
$staticOutputBase = Join-Path $testDir 'static-write-readback'
$staticStatusBase = Join-Path $testDir 'static-write-status'
$log = Join-Path $testDir 'pan.log'
$commandFile = Join-Path $testDir 'pan.cmd'
$command = 'call "{0}" /file:"{1}" /level:Basic "/param:OPCUA_TEST_ENDPOINT={2}" "/param:OPCUA_TEST_OUTPUT={3}" "/param:OPCUA_WRITE_OUTPUT={4}" > "{5}" 2>&1' -f $pan, $ktr, $Endpoint, $outputBase, $writeOutputBase, $log
Set-Content -LiteralPath $commandFile -Value @('@echo off', $command, 'exit /b %ERRORLEVEL%') -Encoding Ascii
try {
    $process = Start-Process -FilePath $env:ComSpec -ArgumentList @('/d', '/c', ('"{0}"' -f $commandFile)) -PassThru -WindowStyle Hidden
    if (-not $process.WaitForExit(120000)) {
        $process.Kill($true); $process.WaitForExit()
        throw "OPC UA Write Pan regression timed out. Log: $log"
    }
    if ($process.ExitCode -ne 0) { throw "OPC UA Write Pan regression failed. Log: $log`n$(Get-Content -LiteralPath $log -Raw)" }
} finally {
    Remove-Item -LiteralPath $propertiesFile -Force -ErrorAction SilentlyContinue
    Remove-Item Env:OPCUA_TEST_USERNAME, Env:OPCUA_TEST_PASSWORD -ErrorAction SilentlyContinue
    if ($null -eq $previousJavaOptions) { Remove-Item Env:PENTAHO_DI_JAVA_OPTIONS -ErrorAction SilentlyContinue }
    else { $env:PENTAHO_DI_JAVA_OPTIONS = $previousJavaOptions }
    if ($null -eq $previousPentahoJavaHome) { Remove-Item Env:PENTAHO_JAVA_HOME -ErrorAction SilentlyContinue }
    else { $env:PENTAHO_JAVA_HOME = $previousPentahoJavaHome }
    if ($null -eq $previousKettleHome) { Remove-Item Env:KETTLE_HOME -ErrorAction SilentlyContinue }
    else { $env:KETTLE_HOME = $previousKettleHome }
    if ($null -eq $previousMetastoreFolder) { Remove-Item Env:PENTAHO_METASTORE_FOLDER -ErrorAction SilentlyContinue }
    else { $env:PENTAHO_METASTORE_FOLDER = $previousMetastoreFolder }
}
$readbackCsv = "$outputBase.csv"
$writeCsv = "$writeOutputBase.csv"
if (-not (Test-Path -LiteralPath $readbackCsv -PathType Leaf)) { throw "Pan did not create its read-back CSV output. Log: $log" }
if (-not (Test-Path -LiteralPath $writeCsv -PathType Leaf)) { throw "Pan did not create its write-status CSV output. Log: $log" }
$readbackRows = @(Import-Csv -LiteralPath $readbackCsv -Delimiter ';')
$writeRows = @(Import-Csv -LiteralPath $writeCsv -Delimiter ';')
$expected = @{
    Int32 = @{ Value = '123'; Type = 'Int32' }
    Boolean = @{ Value = 'true'; Type = 'Boolean' }
    String = @{ Value = 'writer regression'; Type = 'String' }
}
if ($readbackRows.Count -ne 3) { throw "Expected 3 read-back rows, found $($readbackRows.Count). CSV: $readbackCsv" }
if ($writeRows.Count -ne 3) { throw "Expected 3 write-status rows, found $($writeRows.Count). CSV: $writeCsv" }
foreach ($row in $writeRows) {
    $typeName = $row.data_type
    if (-not $expected.ContainsKey($typeName)) { throw "Unexpected input type in output: $typeName" }
    if ($row.opcua_write_success -notin @('Y', 'true', 'True', '1')) {
        throw "Write status was not Good for $($row.node_id): $($row.opcua_write_status)"
    }
    if ($row.opcua_write_status -notmatch '^StatusCode\{name=Good') { throw "Write status was not Good for $($row.node_id): $($row.opcua_write_status)" }
    if ($row.opcua_write_data_type -ne $expected[$typeName].Type) {
        throw "Write result type mismatch for $($row.node_id): type='$($row.opcua_write_data_type)'"
    }
}
foreach ($row in $readbackRows) {
    $typeName = $row.data_type
    if (-not $expected.ContainsKey($typeName)) { throw "Unexpected input type in read-back output: $typeName" }
    if ($row.opcua_status -notmatch '^StatusCode\{name=Good') { throw "Read-back status was not Good for $($row.node_id): $($row.opcua_status)" }
    if ($row.opcua_value_native -ne $expected[$typeName].Value -or $row.opcua_value_type -ne $expected[$typeName].Type) {
        throw "Read-back mismatch for $($row.node_id): value='$($row.opcua_value_native)', type='$($row.opcua_value_type)'"
    }
}
Write-Host "PASS OPC UA Write: 3 rows with Int32, Boolean and String written and read back."

$staticLog = Join-Path $testDir 'pan-static.log'
$staticCommand = 'call "{0}" /file:"{1}" /level:Basic "/param:OPCUA_TEST_ENDPOINT={2}" "/param:OPCUA_STATIC_VALUE=456" "/param:OPCUA_STATIC_OUTPUT={3}" "/param:OPCUA_STATIC_STATUS_OUTPUT={4}" > "{5}" 2>&1' -f $pan, $staticKtr, $Endpoint, $staticOutputBase, $staticStatusBase, $staticLog
Set-Content -LiteralPath $commandFile -Value @('@echo off', $staticCommand, 'exit /b %ERRORLEVEL%') -Encoding Ascii
$process = Start-Process -FilePath $env:ComSpec -ArgumentList @('/d', '/c', ('"{0}"' -f $commandFile)) -PassThru -WindowStyle Hidden
if (-not $process.WaitForExit(120000)) {
    $process.Kill($true); $process.WaitForExit()
    throw "OPC UA static Write Pan regression timed out. Log: $staticLog"
}
if ($process.ExitCode -ne 0) { throw "OPC UA static Write Pan regression failed. Log: $staticLog`n$(Get-Content -LiteralPath $staticLog -Raw)" }
$staticReadbackCsv = "$staticOutputBase.csv"
$staticWriteCsv = "$staticStatusBase.csv"
if (-not (Test-Path -LiteralPath $staticReadbackCsv -PathType Leaf)) { throw "Pan did not create its static read-back CSV. Log: $staticLog" }
if (-not (Test-Path -LiteralPath $staticWriteCsv -PathType Leaf)) { throw "Pan did not create its static write-status CSV. Log: $staticLog" }
$staticReadbackRows = @(Import-Csv -LiteralPath $staticReadbackCsv -Delimiter ';')
$staticWriteRows = @(Import-Csv -LiteralPath $staticWriteCsv -Delimiter ';')
if ($staticReadbackRows.Count -ne 1 -or $staticWriteRows.Count -ne 1) {
    throw "Expected one static write and read-back row; found write=$($staticWriteRows.Count), read-back=$($staticReadbackRows.Count). Logs: $staticLog"
}
if ($staticWriteRows[0].opcua_write_data_type -ne 'Int32' -or
    $staticWriteRows[0].opcua_write_success -notin @('Y', 'true', 'True', '1') -or
    $staticWriteRows[0].opcua_write_status -notmatch '^StatusCode\{name=Good') {
    throw "Static write did not return Good/Int32 status. Log: $staticLog"
}
if ($staticReadbackRows[0].value_native -ne '456' -or
    $staticReadbackRows[0].value_type -ne 'Int32' -or
    $staticReadbackRows[0].status -notmatch '^StatusCode\{name=Good') {
    throw "Static write read-back did not return Good/Int32 value 456. Log: $staticLog"
}
Write-Host 'PASS OPC UA Write single-node mode: one manual Int32 value written with Good status and read back.'
