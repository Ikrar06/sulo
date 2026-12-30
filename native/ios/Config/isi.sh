# What an app that reads the real sites, or their practice twins, carries along.
set -e
cp "$SRCROOT/../../packages/core/src/calendar/data/2026-2027.json" "$TARGET_BUILD_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/"
cp "$SRCROOT/../android/src/main/assets/neosia-main.js" "$TARGET_BUILD_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/"
# NEOSIA's client values come from outside the repository and are never printed.
CLIENT="$TARGET_BUILD_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/neosia-client.txt"
rm -f "$CLIENT"
if [ "$CONFIGURATION" = Release ] && [ -f "$HOME/.sulo-rahasia/neosia.env" ]; then
  ( set +x; . "$HOME/.sulo-rahasia/neosia.env"; printf '%s\n%s\n' "$SULO_NEOSIA_CLIENT_ID" "$SULO_NEOSIA_CLIENT_SECRET" > "$CLIENT" )
fi
