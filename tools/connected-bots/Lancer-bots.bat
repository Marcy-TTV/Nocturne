@echo off
setlocal
cd /d "%~dp0"
set "BOT_NODE=%LOCALAPPDATA%\Nocturne\runtime\node.exe"
if not exist "%BOT_NODE%" (
  where node >nul 2>&1
  if errorlevel 1 (
    echo Installe Node.js 22 ou plus recent.
    pause
    exit /b 1
  )
  set "BOT_NODE=node"
)
set "BOT_CONFIG=config.json"
if /i "%~1"=="--local" set "BOT_CONFIG=config.local.json"
if /i "%~1"=="--offline" set "BOT_CONFIG=config.vps.json"
if not "%~2"=="" set "BOT_CONFIG=%~2"
if not exist "%BOT_CONFIG%" (
  echo Configuration introuvable : "%BOT_CONFIG%".
  pause
  exit /b 1
)
if not exist "node_modules\minecraft-protocol\package.json" (
  where pnpm >nul 2>&1
  if errorlevel 1 (
    echo Installe pnpm puis relance ce fichier.
    pause
    exit /b 1
  )
  call pnpm install --frozen-lockfile
  if errorlevel 1 (
    pause
    exit /b 1
  )
)
set "DEBUG="
"%BOT_NODE%" nocturne-bots.cjs %*
set "BOT_EXIT_CODE=%ERRORLEVEL%"
pause
exit /b %BOT_EXIT_CODE%
