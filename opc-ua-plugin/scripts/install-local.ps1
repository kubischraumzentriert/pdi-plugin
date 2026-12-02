[CmdletBinding()]
param([string]$PdiHome)

$ErrorActionPreference = 'Stop'
$repoDir = Split-Path -Parent $PSScriptRoot
$workspaceDir = Split-Path -Parent $repoDir
$pom = [xml](Get-Content -LiteralPath (Join-Path $repoDir 'pom.xml') -Raw)
$pluginVersion = $pom.project.version

if (-not $PdiHome) { $PdiHome = $env:PDI_HOME }
if (-not $PdiHome) { $PdiHome = Join-Path $workspaceDir 'work\pdi-runtime\data-integration' }
$PdiHome = [System.IO.Path]::GetFullPath($PdiHome)

$archive = Join-Path $repoDir "target\pdi-opcua-plugin-$pluginVersion.zip"
if (-not (Test-Path -LiteralPath $archive -PathType Leaf)) {
    throw "Plugin ZIP not found. Run scripts/build.ps1 first: $archive"
}

$coreJar = Join-Path $PdiHome 'lib\kettle-core-9.4.0.0-343.jar'
if (-not (Test-Path -LiteralPath $coreJar -PathType Leaf)) {
    throw "PDI 9.4.0.0-343 not found under PDI_HOME=$PdiHome"
}

$driveRoot = [System.IO.Path]::GetPathRoot($PdiHome)
if ($PdiHome.TrimEnd('\') -eq $driveRoot.TrimEnd('\')) {
    throw "Refusing to install into a filesystem root: $PdiHome"
}

$pluginsDir = [System.IO.Path]::GetFullPath((Join-Path $PdiHome 'plugins'))
$backupRoot = [System.IO.Path]::GetFullPath((Join-Path $PdiHome 'plugin-backups'))
$pluginDir = [System.IO.Path]::GetFullPath((Join-Path $pluginsDir 'pdi-opcua-plugin'))
$pluginsPrefix = $pluginsDir.TrimEnd('\') + '\'
if (-not $pluginDir.StartsWith($pluginsPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "Refusing to install outside the PDI plugins directory: $pluginDir"
}
if ($backupRoot.StartsWith($pluginsPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "Refusing to store plugin backups inside the PDI plugins directory: $backupRoot"
}

New-Item -ItemType Directory -Force -Path $pluginsDir | Out-Null
$stageRoot = Join-Path $pluginsDir ('.pdi-opcua-plugin-install-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $stageRoot | Out-Null
Write-Warning 'Close Spoon completely before installing the plugin.'

Expand-Archive -LiteralPath $archive -DestinationPath $stageRoot
$stagedPlugin = Join-Path $stageRoot 'pdi-opcua-plugin'
if (-not (Test-Path -LiteralPath $stagedPlugin -PathType Container)) {
    throw "Plugin ZIP does not contain pdi-opcua-plugin/: $archive"
}

$backupDir = $null
if (Test-Path -LiteralPath $pluginDir) {
    New-Item -ItemType Directory -Force -Path $backupRoot | Out-Null
    $backupName = 'pdi-opcua-plugin.backup-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
    $backupDir = Join-Path $backupRoot $backupName
    Move-Item -LiteralPath $pluginDir -Destination $backupDir
}

try {
    Move-Item -LiteralPath $stagedPlugin -Destination $pluginDir
} catch {
    if ($backupDir -and (Test-Path -LiteralPath $backupDir) -and -not (Test-Path -LiteralPath $pluginDir)) {
        Move-Item -LiteralPath $backupDir -Destination $pluginDir
    }
    throw "Plugin installation failed. Previous version was restored when possible. Staging path: $stageRoot. $($_.Exception.Message)"
}

if ($backupDir) { Write-Host "Previous plugin backed up to: $backupDir" }
$remaining = Get-ChildItem -LiteralPath $stageRoot -Force
if ($remaining.Count -eq 0) {
    Remove-Item -LiteralPath $stageRoot
} else {
    Write-Warning "Temporary installation data remains at $stageRoot"
}
Write-Host "Plugin installed to: $pluginDir"
