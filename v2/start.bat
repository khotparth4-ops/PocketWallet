@echo off
title PocketWallet
cd /d "%~dp0"
where node >nul 2>&1
if errorlevel 1 (
  echo PocketWallet needs Node.js. Install the LTS version from https://nodejs.org and open this file again.
  pause
  exit /b 1
)
node scripts\start.mjs
if errorlevel 1 pause
