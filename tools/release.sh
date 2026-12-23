#!/usr/bin/env bash
# Publishes the version on main as a GitHub release. Usage: tools/release.sh [--dry-run]
# Runs on the maintainer's computer, because the signing key never leaves it.
set -euo pipefail
cd "$(dirname "$0")/.."

# Installed apps accept updates signed with this certificate only.
CERTIFICATE=988d8bb7d23e6e8b14a80061ce072aa0ad814237ab2b9eed06f229c2ef898f41
REQUIRED_CHECKS=("Verify" "Device tests")

die() { echo "Stopped: $1" >&2; exit 1; }

dry_run=false
case "${1:-}" in
  "") ;;
  --dry-run) dry_run=true ;;
  *) die "unknown option $1" ;;
esac

version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
code=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)
tag="v$version"
echo "GymTracker $version ($code)"

[[ -f keystore.properties ]] || die "keystore.properties is missing, so the APK would get the debug key"
[[ $(git branch --show-current) == main ]] || die "switch to main first"
[[ -z $(git status --porcelain) ]] || die "there are uncommitted changes"
git fetch --quiet --tags origin main
[[ $(git rev-parse HEAD) == $(git rev-parse origin/main) ]] || die "main differs from GitHub"
[[ -z $(git tag --list "$tag") ]] || die "$tag already exists, raise the version"
previous=$(git tag --list 'v*' --sort=-version:refname | head -1)
previous_code=$(git show "$previous:app/build.gradle.kts" 2>/dev/null | sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' || true)
[[ $code -gt ${previous_code:-0} ]] || die "versionCode $code is not higher than $previous_code in $previous"

passed=$(gh api "repos/{owner}/{repo}/commits/$(git rev-parse HEAD)/check-runs" --jq '.check_runs[] | select(.conclusion == "success") | .name')
for check in "${REQUIRED_CHECKS[@]}"; do
  grep -qxF "$check" <<<"$passed" || die "\"$check\" has not passed on this commit"
done

# The changelog wraps its lines, while a GitHub release shows every line break.
changes=$(awk -v head="## [$version]" '
  index($0, "## [") == 1 { on = index($0, head) == 1; next }
  !on { next }
  /^  +[^ ]/ { sub(/^ +/, " "); line = line $0; next }
  { if (started) print line; line = $0; started = 1 }
  END { if (started) print line }
' CHANGELOG.md)
[[ -n $changes ]] || die "CHANGELOG.md has no entry for $version"

./gradlew assembleRelease --quiet
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}
apksigner=$(find "$sdk/build-tools" -name apksigner -maxdepth 2 | sort -V | tail -1)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
apk="$work/GymTracker-$version.apk"
cp app/build/outputs/apk/release/app-release.apk "$apk"
"$apksigner" verify --print-certs "$apk" | grep -qi "SHA-256 digest: $CERTIFICATE" || die "the APK is signed with a different key"

{
  echo "**Install:** download \`GymTracker-$version.apk\` and open it on the phone, or use Settings > Updates in the app. Needs Android 8.0 or newer."
  echo "$changes"
  echo
  echo "SHA-256: \`$(shasum -a 256 "$apk" | cut -d' ' -f1)\`"
} > "$work/notes.md"

if $dry_run; then
  cat "$work/notes.md"
  echo "Dry run: everything is ready, nothing was published."
  exit
fi
gh release create "$tag" "$apk" --title "GymTracker $version" --notes-file "$work/notes.md" --target "$(git rev-parse HEAD)" --latest
git fetch --quiet --tags origin
