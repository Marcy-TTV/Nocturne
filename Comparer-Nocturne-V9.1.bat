
@echo off
setlocal
title Nocturne - Comparer la V9 et la V9.1
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0tools\v91-preview\start-preview.ps1" %*
set "NOCTURNE_EXIT=%ERRORLEVEL%"
if not "%NOCTURNE_EXIT%"=="0" pause
exit /b %NOCTURNE_EXIT%
