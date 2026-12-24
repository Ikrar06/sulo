# Source this before building: caches go to the external drive when it is mounted.
# The name is the APFS image "SuloBuild" kept on the drive "ikrar".
if [ -d /Volumes/SuloBuild ]; then
  export GRADLE_USER_HOME=/Volumes/SuloBuild/gradle KONAN_DATA_DIR=/Volumes/SuloBuild/konan SULO_DERIVED_DATA=/Volumes/SuloBuild/derived
fi
[ -d "$ANDROID_HOME/platforms" ] || export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
