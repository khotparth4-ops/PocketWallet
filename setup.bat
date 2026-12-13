@echo off
rem One-step setup for the desktop app. Double-click this file.
rem   1. Looks for Java with JavaFX in C:\liberica-jdk-25-full
rem   2. If it is missing, downloads BellSoft Liberica JDK 25 "Full" (Windows x64 ZIP) from BellSoft's
rem      official release list, checks the file's SHA-1, and unzips it to C:\liberica-jdk-25-full
rem   3. Checks that java.exe runs, then starts gui.bat
rem The download part is PowerShell, kept at the bottom of this same file (after the #PS-START# line),
rem so there is no separate .ps1 script for Windows to block.
setlocal
cd /d "%~dp0"
set "JDK_DIR=C:\liberica-jdk-25-full"

echo.
echo === Pocket Wallet setup ===
echo.
echo [1/3] Looking for Java with JavaFX in %JDK_DIR% ...
if exist "%JDK_DIR%\bin\java.exe" (
  echo       Found it. No download needed.
) else (
  echo       Not found. Downloading BellSoft Liberica JDK 25 Full ^(about 350 MB, this can take a few minutes^) ...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$f = '%~f0'; Invoke-Expression ((Get-Content -LiteralPath $f -Raw) -split '(?m)^#PS-START#\r?$')[1]"
  if errorlevel 1 goto download_failed
)

echo.
echo [2/3] Checking that Java runs ...
rem java -version prints to the error stream; keep it in a file and show its first line.
"%JDK_DIR%\bin\java.exe" -version 2> "%TEMP%\pocket-wallet-java-version.txt"
if errorlevel 1 goto java_broken
set /p "JAVA_VERSION_LINE=" < "%TEMP%\pocket-wallet-java-version.txt"
echo       OK: %JAVA_VERSION_LINE%

echo.
echo [3/3] Building and starting Pocket Wallet ...
echo.
call "%~dp0gui.bat"
if errorlevel 1 (
  echo.
  echo Pocket Wallet stopped with an error. Read the messages above.
  pause
  exit /b 1
)
exit /b 0

:download_failed
echo.
echo Sorry, Java could not be downloaded automatically.
echo Check your internet connection and double-click setup.bat again.
echo.
echo Or set it up by hand:
echo   1. Open https://bell-sw.com/pages/downloads/
echo   2. Choose JDK 25, Windows, x86 64-bit, package "Full JDK", ZIP
echo   3. Unzip it so that this file exists: %JDK_DIR%\bin\java.exe
echo   4. Double-click setup.bat again.
echo.
pause
exit /b 1

:java_broken
echo.
echo %JDK_DIR%\bin\java.exe exists but does not run.
echo Delete the folder %JDK_DIR% and double-click setup.bat again to download a fresh copy.
echo.
pause
exit /b 1

#PS-START#
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'   # Windows PowerShell's own progress bar makes downloads very slow
$dest = 'C:\liberica-jdk-25-full'
try {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    if (Test-Path $dest) {
        throw "The folder $dest exists but has no bin\java.exe. Delete it and run setup.bat again."
    }

    Write-Host '      Asking BellSoft for the latest JDK 25 Full (Windows x64, ZIP) ...'
    $api = 'https://api.bell-sw.com/v1/liberica/releases?version-feature=25&version-modifier=latest' +
           '&bitness=64&os=windows&arch=x86&package-type=zip&bundle-type=jdk-full'
    $releases = Invoke-RestMethod -Uri $api -UseBasicParsing
    # Several builds can be listed as latest; take the highest version (25.0.5.1 beats 25.0.5.0.3).
    $release = $releases | Where-Object { $_.FX -and $_.GA } |
        Sort-Object { ($_.version -split '[.+]' | ForEach-Object { '{0:D6}' -f [int]$_ }) -join '.' } -Descending |
        Select-Object -First 1
    if (-not $release) { throw 'BellSoft did not list a JDK 25 Full package for Windows.' }
    if ($release.downloadUrl -notmatch '^https://(github\.com/bell-sw/|download\.bell-sw\.com/)') {
        throw "Unexpected download address: $($release.downloadUrl)"
    }

    $zip = Join-Path $env:TEMP $release.filename
    Write-Host ('      Downloading {0} ({1} MB) ...' -f $release.filename, [math]::Round($release.size / 1MB))
    & curl.exe -L --fail --progress-bar -o $zip $release.downloadUrl
    if ($LASTEXITCODE -ne 0) { throw 'The download did not finish.' }

    Write-Host '      Checking the download is complete (SHA-1 checksum) ...'
    if ((Get-FileHash -LiteralPath $zip -Algorithm SHA1).Hash -ne $release.sha1) {
        Remove-Item -LiteralPath $zip -Force
        throw 'The downloaded file is damaged (its checksum does not match BellSoft''s).'
    }

    Write-Host "      Unzipping to $dest ..."
    $tmp = "$dest.unzipping"
    if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
    New-Item -ItemType Directory -Path $tmp | Out-Null
    & tar.exe -xf $zip -C $tmp
    if ($LASTEXITCODE -ne 0) { throw 'Unzipping failed.' }
    # The ZIP holds one top folder (e.g. jdk-25.0.5-full). Move that folder itself to $dest,
    # so java.exe ends up at $dest\bin\java.exe and not one folder deeper.
    $inner = Get-ChildItem -LiteralPath $tmp -Directory | Select-Object -First 1
    if (-not $inner -or -not (Test-Path (Join-Path $inner.FullName 'bin\java.exe'))) {
        throw 'The ZIP did not contain bin\java.exe.'
    }
    Move-Item -LiteralPath $inner.FullName -Destination $dest
    Remove-Item $tmp -Recurse -Force
    Remove-Item -LiteralPath $zip -Force
    Write-Host '      Installed.'
    exit 0
} catch {
    Write-Host ''
    Write-Host "      Problem: $($_.Exception.Message)"
    exit 1
}
