@echo off
rem Finds a JDK with JavaFX built in (BellSoft Liberica "Full" JDK 25 or similar).
rem Checks the FX_JDK variable first, then C:\liberica-jdk-25-full.
rem Afterwards FX_JDK holds that folder, or is empty if none was found.
rem Every JDK lists its modules in its "release" file, so we look for javafx.controls there.
set "FX_FOUND="
if defined FX_JDK findstr /c:"javafx.controls" "%FX_JDK%\release" > nul 2>&1 && set "FX_FOUND=%FX_JDK%"
if not defined FX_FOUND findstr /c:"javafx.controls" "C:\liberica-jdk-25-full\release" > nul 2>&1 && set "FX_FOUND=C:\liberica-jdk-25-full"
set "FX_JDK=%FX_FOUND%"
