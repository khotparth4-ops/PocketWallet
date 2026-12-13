# Finds a JDK with JavaFX built in (BellSoft Liberica "Full" JDK 25 or similar).
# Checks the FX_JDK variable first, then C:/liberica-jdk-25-full and ~/liberica-jdk-25-full.
# Afterwards FX_JDK holds that folder, or "" if none was found. Use it as ". ./find-fx-jdk.sh".
# Every JDK lists its modules in its "release" file, so we look for javafx.controls there.
FX_FOUND=""
for d in "$FX_JDK" "C:/liberica-jdk-25-full" "$HOME/liberica-jdk-25-full"; do
  if [ -n "$d" ] && grep -q "javafx.controls" "$d/release" 2>/dev/null; then FX_FOUND="$d"; break; fi
done
FX_JDK="$FX_FOUND"
