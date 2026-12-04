#!/bin/bash
if [ -z "$1" ]; then
  echo "Cara pakai: ./release.sh 1.0.4 \"Catatan update\""
  exit 1
fi

VER="$1"
MSG="${2:-Release v$VER}"
CODE=$(grep -oP 'versionCode = \K\d+' app/build.gradle.kts)
NEXT_CODE=$((CODE + 1))

sed -i "s/versionCode = $CODE/versionCode = $NEXT_CODE/g" app/build.gradle.kts
sed -i "s/versionName = \".*\"/versionName = \"$VER\"/g" app/build.gradle.kts
sed -i "s/v[0-9]\+\.[0-9]\+\.[0-9]\+/v$VER/g" README.md

git add .
git commit -m "$MSG"
git push origin main
git tag -f "v$VER"
git push -f origin "v$VER"

echo "🚀 Rilis v$VER (versionCode $NEXT_CODE) dikirim ke GitHub Actions!"
