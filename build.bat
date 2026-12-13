@echo off
rem Compiles src\ and test\ into out\. Needs JDK 17 or newer (javac).
rem Uses %JAVA_HOME%\bin if JAVA_HOME is set, so an old Java 8 on PATH cannot get in the way.
rem Step 1: console app + tests, compiled for Java 17 so any JDK 17+ can run them.
rem Step 2: the JavaFX GUI (src\ui), only if a JDK with JavaFX is found (see find-fx-jdk.bat).
rem         It is compiled by that JDK's own javac: "--release 17" would hide the built-in JavaFX.
setlocal EnableDelayedExpansion
cd /d "%~dp0"
set "JBIN="
if defined JAVA_HOME set "JBIN=%JAVA_HOME%\bin\"
call "%~dp0find-fx-jdk.bat"
rem No JAVA_HOME and no javac on PATH (e.g. right after setup.bat): use the JavaFX JDK for everything.
if not defined JBIN where javac > nul 2>&1 || if defined FX_JDK set "JBIN=%FX_JDK%\bin\"
if exist out rmdir /s /q out
mkdir out
rem javac reads file lists from text files. Paths are quoted and use / so folders with spaces work.
rem "!p:\src\ui\=!"=="!p!" is true when the path does NOT contain \src\ui\.
> out\sources.txt (
  for /r src %%f in (*.java) do (set "p=%%f" & if "!p:\src\ui\=!"=="!p!" echo "!p:\=/!")
  for /r test %%f in (*.java) do (set "p=%%f" & echo "!p:\=/!")
)
"%JBIN%javac" --release 17 -encoding UTF-8 -d out @out\sources.txt
if errorlevel 1 (echo BUILD FAILED & exit /b 1)
if not defined FX_JDK (echo Build OK - console app and tests. GUI skipped: no JDK with JavaFX found, see gui.bat & exit /b 0)
if not exist src\ui (echo Build OK & exit /b 0)
> out\gui-sources.txt (
  for /r src\ui %%f in (*.java) do (set "p=%%f" & echo "!p:\=/!")
)
"%FX_JDK%\bin\javac" -encoding UTF-8 -cp out -d out @out\gui-sources.txt
if errorlevel 1 (echo BUILD FAILED - GUI & exit /b 1)
rem The GUI loads its stylesheet and fonts from the classpath, so copy them next to the classes.
xcopy /s /i /q /y "src\ui\*.css" "out\ui\" > nul 2>&1
xcopy /s /i /q /y "src\ui\*.ttf" "out\ui\" > nul 2>&1
echo Build OK
