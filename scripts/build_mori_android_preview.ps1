param([string]$Gradle = 'gradle')
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$project = Join-Path $root 'android'
$output = Join-Path $root 'work/android-preview'
New-Item -ItemType Directory -Path $output -Force | Out-Null
$gradleCommand = (Get-Command $Gradle -ErrorAction Stop).Source

function Build-Mori($Code, $Version, $Timer) {
    & $gradleCommand -p $project --no-daemon :app:assembleDebug "-PmoriVersionCode=$Code" "-PmoriVersionName=$Version" "-PmoriFocusTimer=$Timer"
    if ($LASTEXITCODE -ne 0) { throw "Mori $Version build failed" }
    $artifact = Join-Path $output "Mori-$Version.apk"
    Copy-Item -LiteralPath (Join-Path $project 'app/build/outputs/apk/debug/app-debug.apk') -Destination $artifact
    Get-FileHash -LiteralPath $artifact -Algorithm SHA256
}

Build-Mori 1 '0.1.0' 'false'
Build-Mori 2 '0.1.1' 'true'
