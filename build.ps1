param([switch]$Check)
$ErrorActionPreference = 'Stop'
if (-not $env:JAVA_HOME -and (Test-Path -LiteralPath "$env:USERPROFILE\.jdks\openjdk-25\bin\java.exe")) {
    $env:JAVA_HOME = "$env:USERPROFILE\.jdks\openjdk-25"
}
if (-not $env:ANDROID_HOME -and (Test-Path -LiteralPath "$env:USERPROFILE\AppData\Local\Android\Sdk")) {
    $env:ANDROID_HOME = "$env:USERPROFILE\AppData\Local\Android\Sdk"
}
$tasks = @(':app:assemblePersonal')
if ($Check) { $tasks += @(':app:testDebugUnitTest', ':app:lintDebug') }
Push-Location -LiteralPath $PSScriptRoot
try {
    & .\gradlew.bat @tasks
    if ($LASTEXITCODE -ne 0) { throw "Gradle exited with code $LASTEXITCODE" }
    # Only a verified candidate is promoted to the project installer.
    Get-Item -LiteralPath .\app\build\outputs\apk\personal\app-personal.apk
} finally {
    Pop-Location
}
