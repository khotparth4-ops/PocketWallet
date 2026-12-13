#!/bin/sh
set -e
cd "$(dirname "$0")"
./build.sh
JBIN=""
if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JBIN="$JAVA_HOME/bin/"
fi
echo "Starting Pocket Wallet Web Frontend at http://127.0.0.1:8080/"
"${JBIN}java" -Dstdout.encoding=UTF-8 -cp out web.WebServer --port 8080 --root web
