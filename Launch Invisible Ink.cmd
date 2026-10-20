@echo off
if not exist "%~dp0release\InvisibleInk-v25\InvisibleInk.exe" (
  echo The app has not been built yet. Run Build.ps1 first.
  pause
  exit /b 1
)
start "" "%~dp0release\InvisibleInk-v25\InvisibleInk.exe"
