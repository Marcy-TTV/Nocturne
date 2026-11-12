@echo off
setlocal
title Nocturne - Serveur de test
cd /d "%~dp0serveur-test"
set "NOCTURNE_JAVA="
for /d %%J in ("%~dp0.tools\jdk*") do if exist "%%~fJ\bin\java.exe" set "NOCTURNE_JAVA=%%~fJ\bin\java.exe"
if not defined NOCTURNE_JAVA (
  echo Java 25 introuvable dans le dossier .tools.
  pause
  exit /b 1
)
findstr /x /c:"eula=true" eula.txt >nul 2>&1
if errorlevel 1 (
  echo Avant de lancer Minecraft, lis les conditions :
  echo https://aka.ms/MinecraftEULA
  echo.
  choice /c ON /n /m "Acceptes-tu l'EULA Minecraft ? [O/N] : "
  if errorlevel 2 exit /b 0
  >eula.txt echo eula=true
)
echo.
echo Connexion dans Minecraft Java 26.3 : localhost:25565
echo Pour devenir administrateur : op TON_PSEUDO dans cette console.
echo En jeu : /nocturne admin
echo Pour arreter proprement : stop dans cette console.
echo.
"%NOCTURNE_JAVA%" -Xms1G -Xmx3G -jar paper.jar --nogui
echo.
echo Le serveur est arrete. Les messages precedents indiquent les erreurs eventuelles.
pause
