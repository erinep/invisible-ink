param([switch]$Verify)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$tools = Join-Path $PSScriptRoot '.android-tools'
if (-not $env:JAVA_HOME) {
    $localJava = Get-ChildItem (Join-Path $tools 'java') -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($localJava) { $env:JAVA_HOME = $localJava.FullName }
}
if (-not $env:ANDROID_HOME -and (Test-Path (Join-Path $tools 'sdk'))) {
    $env:ANDROID_HOME = Join-Path $tools 'sdk'
}
$env:GRADLE_USER_HOME = Join-Path $tools 'gradle-home'
if (-not $env:JAVA_HOME -or -not $env:ANDROID_HOME) {
    throw 'Set JAVA_HOME to a Java 17 installation and ANDROID_HOME to an Android SDK with platform 35 and build tools 35.0.0.'
}
$tasks = @('assembleDebug')
if ($Verify) { $tasks += 'testDebugUnitTest', 'lintDebug' }
& './Android/gradlew.bat' -p Android @tasks --no-daemon
if ($LASTEXITCODE -ne 0) { throw 'Android build or verification failed.' }
Write-Host 'APK: Android/app/build/outputs/apk/debug/app-debug.apk'
