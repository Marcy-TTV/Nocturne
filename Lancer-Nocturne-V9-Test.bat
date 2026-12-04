@echo off
setlocal
title Nocturne V9 - Test local avec bots
call "%~dp0Lancer-Nocturne-V9.bat" -TestWithBots %*
exit /b %ERRORLEVEL%
