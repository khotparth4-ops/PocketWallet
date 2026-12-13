#!/bin/sh
# Builds and runs all automated tests. Exit code 1 means at least one test failed.
set -e
cd "$(dirname "$0")"
./build.sh
JBIN=""
if [ -n "$JAVA_HOME" ]; then JBIN="$JAVA_HOME/bin/"; fi
"${JBIN}java" -Dstdout.encoding=UTF-8 -cp out TestRunner
