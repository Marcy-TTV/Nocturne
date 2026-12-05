
@echo off
setlocal
title Nocturne V9.1 - Epic Medieval Village
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0tools\v9-arena\start-local.ps1" -Runtime "%LOCALAPPDATA%\Nocturne-V91-Paper" -Port 25598 -ServerMotd "Nocturne V9.1 - Epic Medieval Village" %*
set "NOCTURNE_EXIT=%ERRORLEVEL%"
if not "%NOCTURNE_EXIT%"=="0" pause
exit /b %NOCTURNE_EXIT%
