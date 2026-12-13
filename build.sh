#!/bin/sh
# Compiles src/ and test/ into out/. Needs JDK 17 or newer (javac).
# Step 1: console app + tests, compiled for Java 17 so any JDK 17+ can run them.
# Step 2: the JavaFX GUI (src/gui), only if a JDK with JavaFX is found (see find-fx-jdk.sh).
#         It is compiled by that JDK's own javac: "--release 17" would hide the built-in JavaFX.
set -e
cd "$(dirname "$0")"
JBIN=""
if [ -n "$JAVA_HOME" ]; then JBIN="$JAVA_HOME/bin/"; fi
. ./find-fx-jdk.sh
rm -rf out && mkdir out
find src test -name "*.java" -not -path "src/ui/*" > out/sources.txt
"${JBIN}javac" --release 17 -encoding UTF-8 -d out @out/sources.txt
if [ -z "$FX_JDK" ]; then
  echo "Build OK - console app and tests. GUI skipped: no JDK with JavaFX found, see gui.sh"
  exit 0
fi
if [ -d src/ui ]; then
  find src/ui -name "*.java" > out/gui-sources.txt
  "$FX_JDK/bin/javac" -encoding UTF-8 -cp out -d out @out/gui-sources.txt
  # The GUI loads its stylesheet and fonts from the classpath, so copy them next to the classes.
  (cd src && find ui \( -name "*.css" -o -name "*.ttf" \) -exec cp --parents {} ../out/ \;)
fi
echo "Build OK"
