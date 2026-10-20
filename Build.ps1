param([switch]$Test)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$env:DOTNET_CLI_HOME = Join-Path $PSScriptRoot '.build-home'
$env:NUGET_PACKAGES = Join-Path $PSScriptRoot '.packages'
$env:DOTNET_CLI_TELEMETRY_OPTOUT = '1'
$env:DOTNET_SKIP_FIRST_TIME_EXPERIENCE = '1'
$env:DOTNET_GENERATE_ASPNET_CERTIFICATE = 'false'
if ($Test) {
    dotnet build InvisibleInk.Tests/InvisibleInk.Tests.csproj -c Release --disable-build-servers -p:UseSharedCompilation=false
    if ($LASTEXITCODE -ne 0) { throw 'Test build failed.' }
    & './InvisibleInk.Tests/bin/Release/net8.0-windows10.0.19041.0/InvisibleInk.Tests.exe' .test-output
    if ($LASTEXITCODE -ne 0) { throw 'Integration checks failed. See .test-output/results.txt.' }
}
dotnet publish InvisibleInk/InvisibleInk.csproj -c Release --self-contained false -o release/InvisibleInk-v25 --disable-build-servers -p:UseSharedCompilation=false
if ($LASTEXITCODE -ne 0) { throw 'Publish failed.' }
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'README.md') -Destination (Join-Path $PSScriptRoot 'release/InvisibleInk-v25/Read me.md')
Write-Host 'Ready: release/InvisibleInk-v25/InvisibleInk.exe'
