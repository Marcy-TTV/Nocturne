@echo off
setlocal
cd /d "%~dp0"
chcp 65001 >nul
title Nocturne 1.0.1 - Console Paper
set "ROOT=%~dp0"
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%ROOT%Nocturne-Console.ps1" -Root "%ROOT%"
set "EXITCODE=%errorlevel%"
echo.
if not "%EXITCODE%"=="0" echo Le serveur s'est arrete avec le code %EXITCODE%.
pause
exit /b %EXITCODE%
