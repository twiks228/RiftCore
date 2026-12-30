@echo off
cd /d "%~dp0"
powershell.exe -NoProfile -File "%~dp0build.ps1" %*
set "result=%errorlevel%"
if not "%result%"=="0" echo Build failed. See README for setup and troubleshooting.
pause
exit /b %result%
