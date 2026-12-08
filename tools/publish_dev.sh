#!/usr/bin/env bash
# Builds a development APK and publishes it to the private debug repository as release dev-<versionCode>.
# Phones in debug mode install it on their own the next time the keyboard hides (every 15 minutes at most).
# The APK is signed with this machine's debug key, the same key as the build first installed on the phone.
set -euo pipefail
cd "$(dirname "$0")/.."
REPO=dm17ryk/SmartAIKeyboard-debug
CODE=$(bash tools/dev_release.sh reserve "$REPO")   # creates the tag dev-N; shared with CI's dev-build.yml
SHA=$(git rev-parse --short HEAD)
BRANCH=$(git rev-parse --abbrev-ref HEAD)
DIRTY=$(git status --porcelain --untracked-files=no | head -c1)
NAME="dev-$CODE-$SHA${DIRTY:+-dirty}"
./gradlew --console=plain -q assembleDebug -PversionCode="$CODE" -PversionName="$NAME"
APK=app/build/outputs/apk/debug/app-debug.apk
cp "$APK" "app/build/smartaikeyboard-$NAME.apk"
# Marked latest unless a higher build (e.g. CI's) is already out.
bash tools/dev_release.sh publish "$REPO" "$CODE" "app/build/smartaikeyboard-$NAME.apk" "$NAME" \
  "Branch $BRANCH, commit $SHA${DIRTY:+ (with uncommitted changes)}"
