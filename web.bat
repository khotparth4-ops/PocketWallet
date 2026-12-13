@echo off
setlocal
cd /d "%~dp0"
call build.bat
if errorlevel 1 exit /b 1

set "JBIN="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JBIN=%JAVA_HOME%\bin\"
if not defined JBIN (
  call find-fx-jdk.bat
  if defined FX_JDK set "JBIN=%FX_JDK%\bin\"
)

chcp 65001 > nul
echo Starting Pocket Wallet Web Frontend at http://127.0.0.1:8080/
start "" http://127.0.0.1:8080/
"%JBIN%java" -Dstdout.encoding=UTF-8 -cp out web.WebServer --port 8080 --root web
endlocal
