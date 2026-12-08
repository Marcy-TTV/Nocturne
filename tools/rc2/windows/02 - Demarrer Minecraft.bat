@echo off
setlocal
cd /d "%~dp0"
chcp 65001 >nul
title Nocturne - Serveur officiel 1.0.0
set "PSModulePath=%SystemRoot%\System32\WindowsPowerShell\v1.0\Modules"
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0outils\Controle-Nocturne.ps1" -Action Minecraft
set "nocturneExit=%errorlevel%"
echo.
pause
exit /b %nocturneExit%
