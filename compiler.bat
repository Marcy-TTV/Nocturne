@echo off
setlocal
cd /d "%~dp0"
for /d %%J in ("%~dp0.tools\jdk*") do set "JAVA_HOME=%%~fJ"
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
call "%~dp0gradlew.bat" build
exit /b %ERRORLEVEL%
