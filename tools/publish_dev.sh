#!/usr/bin/env bash
# Builds a development APK and publishes it to the private debug repository as release dev-<versionCode>.
# Phones in debug mode install it on their own the next time the keyboard hides (every 15 minutes at most).
# The APK is signed with this machine's debug key, the same key as the build first installed on the phone.
set -euo pipefail
cd "$(dirname "$0")/.."
REPO=dm17ryk/SmartAIKeyboard-debug
# Minutes since 1970, but above every dev-N already published (CI's dev-build.yml does the same).
NOW=$(( $(date +%s) / 60 ))
TOP=$(gh release list -R "$REPO" --limit 200 --json tagName \
  --jq '[.[].tagName | select(test("^dev-[0-9]+$")) | ltrimstr("dev-") | tonumber] | max // 0')
CODE=$(( NOW > TOP ? NOW : TOP + 1 ))
SHA=$(git rev-parse --short HEAD)
BRANCH=$(git rev-parse --abbrev-ref HEAD)
DIRTY=$(git status --porcelain --untracked-files=no | head -c1)
NAME="dev-$CODE-$SHA${DIRTY:+-dirty}"
./gradlew --console=plain -q assembleDebug -PversionCode="$CODE" -PversionName="$NAME"
APK=app/build/outputs/apk/debug/app-debug.apk
cp "$APK" "app/build/smartaikeyboard-$NAME.apk"
gh release create "dev-$CODE" "app/build/smartaikeyboard-$NAME.apk" -R "$REPO" \
  --title "$NAME" --notes "Branch $BRANCH, commit $SHA${DIRTY:+ (with uncommitted changes)}" --latest
echo "published dev-$CODE ($NAME)"
