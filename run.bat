@echo off
rem Builds and starts the app. chcp 65001 switches the console to UTF-8 so the rupee sign prints correctly.
cd /d "%~dp0"
call "%~dp0build.bat" || exit /b 1
set "JBIN="
if defined JAVA_HOME set "JBIN=%JAVA_HOME%\bin\"
call "%~dp0find-fx-jdk.bat"
rem No JAVA_HOME and no javac on PATH (e.g. right after setup.bat): use the JavaFX JDK.
if not defined JBIN where javac > nul 2>&1 || if defined FX_JDK set "JBIN=%FX_JDK%\bin\"
chcp 65001 > nul
"%JBIN%java" -Dstdout.encoding=UTF-8 -cp out app.Main
