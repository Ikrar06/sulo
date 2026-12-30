# Only for the build "Latihan": the practice servers' addresses come from the command line and never from the repo, and
# only this build may speak plain http.
set -e
plist="$TARGET_BUILD_DIR/$INFOPLIST_PATH"
put() { /usr/libexec/PlistBuddy -c "Delete :$1" "$plist" 2>/dev/null || true; /usr/libexec/PlistBuddy -c "Add :$1 $2" "$plist"; }
for site in SIKOLA NEOSIA NEOSIA_API SIPAKAMASE; do
  eval "address=\${SULO_UJI_$site}"
  [ -n "$address" ] || { echo "error: SULO_UJI_$site is not set"; exit 1; }
  put "SuloUji$site" "string ${address%/}"
done
put NSAppTransportSecurity dict
/usr/libexec/PlistBuddy -c "Add :NSAppTransportSecurity:NSAllowsArbitraryLoads bool true" "$plist"
cp "$SRCROOT/../../packages/core/src/calendar/data/2026-2027.json" "$TARGET_BUILD_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/"
cp "$SRCROOT/../android/src/main/assets/neosia-main.js" "$TARGET_BUILD_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/"
