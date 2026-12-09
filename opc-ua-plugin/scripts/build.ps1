[CmdletBinding()]
param(
    [string]$PdiHome,
    [string]$PdiJavaHome,
    [string]$MavenBin,
    [string]$MavenRepo
)

$ErrorActionPreference = 'Stop'

$repoDir = Split-Path -Parent $PSScriptRoot
$workspaceDir = Split-Path -Parent $repoDir
$pom = [xml](Get-Content -LiteralPath (Join-Path $repoDir 'pom.xml') -Raw)
$pluginVersion = $pom.project.version

if (-not $PdiHome) { $PdiHome = $env:PDI_HOME }
if (-not $PdiHome) { $PdiHome = Join-Path $workspaceDir 'work\pdi-runtime\data-integration' }

if (-not $PdiJavaHome) { $PdiJavaHome = $env:PDI_JAVA_HOME }
if (-not $PdiJavaHome) { $PdiJavaHome = Join-Path $workspaceDir 'work\tools\java11' }

if (-not $MavenBin) { $MavenBin = $env:MAVEN_BIN }
if (-not $MavenBin) { $MavenBin = Join-Path $workspaceDir 'work\tools\maven\bin\mvn.cmd' }

if (-not $MavenRepo) { $MavenRepo = $env:PDI_MAVEN_REPO }
if (-not $MavenRepo) { $MavenRepo = Join-Path $workspaceDir 'work\m2-windows' }

$PdiHome = [System.IO.Path]::GetFullPath($PdiHome)
$PdiJavaHome = [System.IO.Path]::GetFullPath($PdiJavaHome)
$MavenRepo = [System.IO.Path]::GetFullPath($MavenRepo)
$mavenCommand = $MavenBin

if (-not (Test-Path -LiteralPath $mavenCommand -PathType Leaf)) {
    $resolvedMaven = Get-Command $mavenCommand -ErrorAction SilentlyContinue
    if (-not $resolvedMaven -and $mavenCommand -eq (Join-Path $workspaceDir 'work\tools\maven\bin\mvn.cmd')) {
        $resolvedMaven = Get-Command mvn.cmd -ErrorAction SilentlyContinue
        if (-not $resolvedMaven) { $resolvedMaven = Get-Command mvn -ErrorAction SilentlyContinue }
    }
    if ($resolvedMaven) {
        $mavenCommand = $resolvedMaven.Source
    } else {
        throw "Maven not found. Set MAVEN_BIN to mvn.cmd or install Maven on PATH."
    }
}

$javaExe = Join-Path $PdiJavaHome 'bin\java.exe'
$jarExe = Join-Path $PdiJavaHome 'bin\jar.exe'
if (-not (Test-Path -LiteralPath $javaExe -PathType Leaf) -or -not (Test-Path -LiteralPath $jarExe -PathType Leaf)) {
    throw "JDK 11 not found under PDI_JAVA_HOME=$PdiJavaHome. Set PDI_JAVA_HOME to a JDK 11 installation."
}

$oldErrorActionPreference = $ErrorActionPreference
try {
    # java -version writes to stderr; PowerShell 7 treats native stderr as an
    # error record when ErrorActionPreference is Stop. Capture it as text.
    $ErrorActionPreference = 'Continue'
    $javaVersion = (& $javaExe -version 2>&1 | Out-String)
} finally {
    $ErrorActionPreference = $oldErrorActionPreference
}
if ($javaVersion -notmatch 'version\s+"11\.') {
    throw "JDK 11 is required, but PDI_JAVA_HOME reports: $($javaVersion.Trim())"
}

foreach ($requiredJar in @('kettle-core', 'kettle-engine', 'kettle-ui-swt', 'pentaho-encryption-support')) {
    $requiredPath = Join-Path $PdiHome "lib\$requiredJar-9.4.0.0-343.jar"
    if (-not (Test-Path -LiteralPath $requiredPath -PathType Leaf)) {
        throw "PDI 9.4.0.0-343 not found under PDI_HOME=$PdiHome (missing $requiredPath)."
    }
}

$swtJar = Join-Path $PdiHome 'libswt\win64\swt.jar'
if (-not (Test-Path -LiteralPath $swtJar -PathType Leaf)) {
    throw "Windows x64 SWT JAR not found at $swtJar"
}

$workDir = Join-Path $workspaceDir 'work'
$swtClasses = Join-Path $workDir 'pdi-swt-classes-win64'
$compileJar = Join-Path $workDir 'pdi-swt-compile-win64.jar'
New-Item -ItemType Directory -Force -Path $workDir, $MavenRepo | Out-Null

$workPrefix = ([System.IO.Path]::GetFullPath($workDir).TrimEnd('\') + '\')
$swtClassesFull = [System.IO.Path]::GetFullPath($swtClasses)
if (-not $swtClassesFull.StartsWith($workPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "Refusing to replace SWT classes outside the generated work directory: $swtClassesFull"
}
if (Test-Path -LiteralPath $swtClassesFull) {
    Remove-Item -LiteralPath $swtClassesFull -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $swtClassesFull | Out-Null

Push-Location $swtClassesFull
try {
    & $jarExe xf $swtJar
    if ($LASTEXITCODE -ne 0) { throw "Could not extract SWT classes from $swtJar" }
} finally {
    Pop-Location
}
if (-not (Test-Path -LiteralPath (Join-Path $swtClassesFull 'org\eclipse\swt'))) {
    throw "The SWT JAR did not contain org/eclipse/swt classes: $swtJar"
}

& $jarExe cf $compileJar -C $swtClassesFull org
if ($LASTEXITCODE -ne 0) { throw "Could not create SWT compile JAR: $compileJar" }

function Invoke-Maven {
    param([string[]]$MavenArgs)
    & $mavenCommand @MavenArgs
    if ($LASTEXITCODE -ne 0) { throw "Maven failed with exit code $LASTEXITCODE." }
}

$oldJavaHome = $env:JAVA_HOME
$env:JAVA_HOME = $PdiJavaHome
try {
    $installSpecs = @(
        @{ GroupId = 'pentaho-kettle'; ArtifactId = 'kettle-core'; File = (Join-Path $PdiHome 'lib\kettle-core-9.4.0.0-343.jar') },
        @{ GroupId = 'pentaho-kettle'; ArtifactId = 'kettle-engine'; File = (Join-Path $PdiHome 'lib\kettle-engine-9.4.0.0-343.jar') },
        @{ GroupId = 'pentaho-kettle'; ArtifactId = 'metastore'; File = (Join-Path $PdiHome 'lib\metastore-9.4.0.0-343.jar') },
        @{ GroupId = 'pentaho-kettle'; ArtifactId = 'kettle-ui-swt'; File = (Join-Path $PdiHome 'lib\kettle-ui-swt-9.4.0.0-343.jar') },
        @{ GroupId = 'pentaho-kettle'; ArtifactId = 'pentaho-encryption-support'; File = (Join-Path $PdiHome 'lib\pentaho-encryption-support-9.4.0.0-343.jar') },
        @{ GroupId = 'org.eclipse.platform'; ArtifactId = 'org.eclipse.swt'; File = $compileJar }
    )
    foreach ($spec in $installSpecs) {
        $version = if ($spec.ArtifactId -eq 'org.eclipse.swt') { '3.121.0' } else { '9.4.0.0-343' }
        Invoke-Maven -MavenArgs @(
            '-q',
            "-Dmaven.repo.local=$MavenRepo",
            'install:install-file',
            "-Dfile=$($spec.File)",
            "-DgroupId=$($spec.GroupId)",
            "-DartifactId=$($spec.ArtifactId)",
            "-Dversion=$version",
            '-Dpackaging=jar',
            '-DgeneratePom=true'
        )
    }

    Invoke-Maven -MavenArgs @(
        '-f',
        (Join-Path $repoDir 'pom.xml'),
        "-Dmaven.repo.local=$MavenRepo",
        'package'
    )
} finally {
    $env:JAVA_HOME = $oldJavaHome
}

$archive = Join-Path $repoDir "target\pdi-opcua-plugin-$pluginVersion.zip"
if (-not (Test-Path -LiteralPath $archive -PathType Leaf)) {
    throw "Build completed without producing the expected plugin ZIP: $archive"
}
Write-Host "Plugin ZIP built: $archive"
