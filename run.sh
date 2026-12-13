#!/bin/sh
# Builds and starts the app.
set -e
cd "$(dirname "$0")"
./build.sh
JBIN=""
if [ -n "$JAVA_HOME" ]; then JBIN="$JAVA_HOME/bin/"; fi
"${JBIN}java" -Dstdout.encoding=UTF-8 -cp out app.Main
