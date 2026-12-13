#!/bin/sh
# Builds and starts the JavaFX desktop app. Do not run the console app at the same time.
set -e
cd "$(dirname "$0")"
. ./find-fx-jdk.sh
if [ -z "$FX_JDK" ]; then
  echo "No JDK with JavaFX found. To set it up:"
  echo "  1. Download \"Liberica JDK 25\", package \"Full JDK\", for your OS from https://bell-sw.com/pages/downloads/"
  echo "  2. Unzip it and set FX_JDK to that folder (it must contain bin/java)"
  echo "  3. Run ./gui.sh again."
  exit 1
fi
./build.sh
"$FX_JDK/bin/java" -Dstdout.encoding=UTF-8 --enable-native-access=javafx.graphics -cp out ui.PocketWalletApp
