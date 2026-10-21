param(
    [string]$Serial,
    [switch]$Verify,
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$adb = Join-Path $PSScriptRoot '.android-tools/sdk/platform-tools/adb.exe'
if (-not (Test-Path -LiteralPath $adb)) { throw 'Local Android tools are missing.' }
$inventory = & $adb devices
if ($LASTEXITCODE -ne 0) { throw 'Could not contact ADB.' }
$devices = @($inventory | ForEach-Object {
    if ($_ -match '^(\S+)\s+(device|unauthorized|offline)\s*$') {
        [pscustomobject]@{ Serial = $Matches[1]; State = $Matches[2] }
    }
} | Where-Object { $_.Serial -notlike 'emulator-*' })
if ($Serial) { $devices = @($devices | Where-Object { $_.Serial -eq $Serial }) }
if ($devices.Count -ne 1) { throw 'Connect one physical tablet, or specify its -Serial explicitly.' }
$target = $devices[0]
if ($target.State -ne 'device') {
    throw "Tablet is $($target.State). Unlock it and accept the USB debugging prompt, then retry."
}
if ($Verify -and $SkipBuild) { throw 'Use -Verify with a build; it cannot be combined with -SkipBuild.' }
if (-not $SkipBuild) { & "$PSScriptRoot/Build-Android.ps1" -Verify:$Verify }
$apk = Join-Path $PSScriptRoot 'Android/app/build/outputs/apk/debug/app-debug.apk'
if (-not (Test-Path -LiteralPath $apk)) { throw 'Build an APK before installing.' }
Write-Host "Updating tablet $($target.Serial)…"
# Replace the installed package while retaining its private library. Never uninstall
# or downgrade as a workaround for an incompatible signature or version.
& $adb -s $target.Serial install -r $apk
if ($LASTEXITCODE -ne 0) { throw 'Update failed. Existing app data has not been cleared.' }
& $adb -s $target.Serial shell am start -n ca.invisibleink/.MainActivity
if ($LASTEXITCODE -ne 0) { throw 'Installed successfully, but the app could not be opened.' }
Write-Host 'Tablet updated and Invisible Ink opened.'
