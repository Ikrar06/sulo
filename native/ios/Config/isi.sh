# What an app that reads the real sites, or their practice twins, carries along.
set -e
cp "$SRCROOT/../../packages/core/src/calendar/data/2026-2027.json" "$TARGET_BUILD_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/"
cp "$SRCROOT/../android/src/main/assets/neosia-main.js" "$TARGET_BUILD_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/"
