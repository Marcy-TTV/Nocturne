@echo off
setlocal
title Nocturne - Serveur local avec bots
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0tools\connected-bots\start-local.ps1"
set "NOCTURNE_EXIT=%ERRORLEVEL%"
if not "%NOCTURNE_EXIT%"=="0" pause
exit /b %NOCTURNE_EXIT%
