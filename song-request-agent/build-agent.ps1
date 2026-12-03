param(
    [string]$BeatorajaJar = $env:BEATORAJA_JAR
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$SrcDir = Join-Path $Root "src"
$ResSrcDir = Join-Path $Root "resources"
$BuildDir = Join-Path $Root "build\classes"
$OutJar = Join-Path $Root "build\songrequest.jar"

if ([string]::IsNullOrWhiteSpace($BeatorajaJar)) {
    $Candidates = @(
        (Join-Path $Root "beatoraja.jar"),
        (Join-Path (Split-Path -Parent $Root) "beatoraja.jar")
    )
    foreach ($c in $Candidates) {
        if (Test-Path $c) {
            $BeatorajaJar = $c
            break
        }
    }
}

if ([string]::IsNullOrWhiteSpace($BeatorajaJar) -or -not (Test-Path $BeatorajaJar)) {
    throw @"
beatoraja.jar not found.
Please pass -BeatorajaJar or set the BEATORAJA_JAR environment variable, e.g.:
  .\build-agent.ps1 -BeatorajaJar "C:\path\to\beatoraja.jar"
or:
  `$env:BEATORAJA_JAR = "C:\path\to\beatoraja.jar"
  .\build-agent.ps1
"@
}

if (Test-Path $BuildDir) { Remove-Item -Recurse -Force $BuildDir }
New-Item -ItemType Directory -Force -Path $BuildDir | Out-Null

$Manifest = Join-Path $Root "build\MANIFEST.MF"
@"
Manifest-Version: 1.0
Premain-Class: raja.songreq.AgentMain
Can-Redefine-Classes: false
Can-Retransform-Classes: false
"@ | Set-Content -Encoding Ascii $Manifest

$JavaFiles = Get-ChildItem -Path $SrcDir -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
Write-Host "Compiling $($JavaFiles.Count) source files with --release 11 against $BeatorajaJar..."
& javac --release 11 -encoding UTF-8 -cp $BeatorajaJar -d $BuildDir @JavaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "Packaging $OutJar..."
if (Test-Path $ResSrcDir) {
    Copy-Item -Path (Join-Path $ResSrcDir "*") -Destination $BuildDir -Recurse -Force
}
& jar cfm $OutJar $Manifest -C $BuildDir .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }

Write-Host "Built $OutJar"
