@echo off
cd /d "%~dp0"
if not exist "build\app\SignatureScanner.jar" (
  echo Build the project first using build-windows.ps1
  pause
  exit /b 1
)
java -jar "build\app\SignatureScanner.jar"
if errorlevel 1 pause
