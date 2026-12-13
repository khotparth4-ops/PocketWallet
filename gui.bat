@echo off
rem Builds and starts the JavaFX desktop app. Do not run the console app at the same time.
cd /d "%~dp0"
call "%~dp0find-fx-jdk.bat"
if not defined FX_JDK (
  echo.
  echo No JDK with JavaFX found. To set it up:
  echo   1. Download "Liberica JDK 25", package "Full JDK", Windows x64, ZIP from https://bell-sw.com/pages/downloads/
  echo   2. Unzip it and rename the folder so this file exists: C:\liberica-jdk-25-full\bin\java.exe
  echo      ^(or unzip anywhere and set the FX_JDK variable to that folder^)
  echo   3. Double-click gui.bat again.
  exit /b 1
)
call "%~dp0build.bat" || exit /b 1
rem --enable-native-access lets JavaFX load its graphics DLLs without a warning on new JDKs.
"%FX_JDK%\bin\java" -Dstdout.encoding=UTF-8 --enable-native-access=javafx.graphics -cp out ui.PocketWalletApp
