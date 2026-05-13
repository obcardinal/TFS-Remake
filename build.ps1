param(
    [string]$IdeaHome = "",
    [string]$BuildDir = "build\manual",
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

function Resolve-IdeaHome {
    param([string]$ExplicitPath)

    if ($ExplicitPath -and (Test-Path $ExplicitPath)) {
        return (Resolve-Path $ExplicitPath).Path
    }

    if ($env:IDEA_HOME -and (Test-Path $env:IDEA_HOME)) {
        return (Resolve-Path $env:IDEA_HOME).Path
    }

    $candidates = @(
        "C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2022.3.3",
        "C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2022.3",
        "C:\Program Files\JetBrains\IntelliJ IDEA 2022.3.3",
        "C:\Program Files\JetBrains\IntelliJ IDEA 2022.3"
    )

    foreach ($candidate in $candidates) {
        if (Test-Path $candidate) {
            return (Resolve-Path $candidate).Path
        }
    }

    throw "IntelliJ IDEA home was not found. Pass -IdeaHome or set IDEA_HOME."
}

function Require-Command {
    param([string]$Name)

    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "Required command was not found on PATH: $Name"
    }
}

function Write-SourceList {
    param(
        [string]$SourceRoot,
        [string]$OutputFile
    )

    Get-ChildItem $SourceRoot -Recurse -Filter *.java |
        ForEach-Object { $_.FullName } |
        Set-Content -Encoding UTF8 $OutputFile
}

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

$resolvedIdeaHome = Resolve-IdeaHome $IdeaHome
$ideaLib = Join-Path $resolvedIdeaHome "lib"
if (-not (Test-Path $ideaLib)) {
    throw "IntelliJ IDEA lib directory was not found: $ideaLib"
}

Require-Command "javac"
Require-Command "jar"

$mainClasses = Join-Path $BuildDir "classes"
$testClasses = Join-Path $BuildDir "test-classes"
$pluginRoot = Join-Path $BuildDir "tfs-remake"
$pluginLib = Join-Path $pluginRoot "lib"
$sourcesFile = Join-Path $BuildDir "sources-main.txt"
$testSourcesFile = Join-Path $BuildDir "sources-test.txt"
$pluginJar = Join-Path $pluginLib "tfs-remake.jar"
$pluginZip = Join-Path $BuildDir "tfs-remake.zip"

Remove-Item -Recurse -Force $BuildDir -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force $mainClasses, $testClasses, $pluginLib | Out-Null

$classpath = "$ideaLib\*;lib\*"

Write-Host "Using IntelliJ IDEA home: $resolvedIdeaHome"
Write-Host "Compiling plugin sources..."
Write-SourceList "src\main\java" $sourcesFile
javac --release 11 -cp $classpath -d $mainClasses "@$sourcesFile"

Write-Host "Copying plugin resources..."
Copy-Item "src\main\resources\*" $mainClasses -Recurse -Force

Write-Host "Creating plugin jar..."
jar cf $pluginJar -C $mainClasses .
Copy-Item "lib\*.jar" $pluginLib -Force

if (-not $SkipTests) {
    Write-Host "Compiling test runners..."
    Write-SourceList "src\test\java" $testSourcesFile
    javac --release 11 -cp "$mainClasses;$classpath" -d $testClasses "@$testSourcesFile"

    Write-Host "Running smoke test runners..."
    $runnerClasspath = "$testClasses;$mainClasses;$classpath"
    java -cp $runnerClasspath org.jetbrains.tfsIntegration.core.tfs.WorkstationSourceOwnedCacheTestRunner
    java -cp $runnerClasspath org.jetbrains.tfsIntegration.core.RestTfvcCheckinMappingSourceTestRunner
    java -cp $runnerClasspath org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingStatusTestRunner
}

Write-Host "Creating plugin ZIP..."
Compress-Archive -Path $pluginRoot -DestinationPath $pluginZip -Force

Write-Host "Build completed: $pluginZip"
