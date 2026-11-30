@echo off
if not "%~1"=="" (
  call "%~dp0tools\connected-bots\Lancer-bots.bat" %*
) else (
  call "%~dp0tools\connected-bots\Lancer-bots.bat" --local %*
)
exit /b %ERRORLEVEL%
