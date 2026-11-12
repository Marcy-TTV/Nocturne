@echo off
if /i "%~1"=="--online" (
  call "%~dp0tools\connected-bots\Lancer-bots.bat"
) else (
  call "%~dp0tools\connected-bots\Lancer-bots.bat" --local %*
)
exit /b %ERRORLEVEL%
