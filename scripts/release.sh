#!/bin/sh
# 發佈 GitHub Release 並附上簽章 APK。
#
# 用法：
#   ./gradlew assembleRelease
#   sh scripts/release.sh            # 版本號從 app/build.gradle.kts 的 versionName 讀取
#   sh scripts/release.sh 1.3        # 或明確指定
#
# 需要 GitHub token（fine-grained PAT，權限：Contents 讀寫）：
#   1. 環境變數 GITHUB_TOKEN
#   2. 或 GITHUB_PAT_FILE 指定的檔案
#   3. 或預設路徑 ~/.config/taichung_bus/github_pat
set -eu

REPO="NateYeh/taichung_bus"
DIR=$(cd "$(dirname "$0")/.." && pwd)
cd "$DIR"

APK="app/build/outputs/apk/release/app-release.apk"
VERSION=${1:-$(sed -n 's/^ *versionName *= *"\(.*\)"/\1/p' app/build.gradle.kts)}
VERSION_CODE=$(sed -n 's/^ *versionCode *= *\([0-9]*\)/\1/p' app/build.gradle.kts)
TAG="v${VERSION}"
ASSET="taichung-bus-${VERSION}.apk"

if [ -z "$VERSION" ]; then
    echo "讀不到版本號，請明確指定：sh scripts/release.sh 1.3" >&2
    exit 1
fi

if [ ! -f "$APK" ]; then
    echo "找不到 $APK，請先執行 ./gradlew assembleRelease" >&2
    exit 1
fi

TOKEN=${GITHUB_TOKEN:-$(cat "${GITHUB_PAT_FILE:-$HOME/.config/taichung_bus/github_pat}" 2>/dev/null || true)}
if [ -z "$TOKEN" ]; then
    echo "缺少 GitHub token（GITHUB_TOKEN 或 ~/.config/taichung_bus/github_pat）" >&2
    exit 1
fi

# 確認 tag 沒有遠端既有 release，避免覆蓋
if curl -sf -H "Authorization: Bearer $TOKEN" -H "Accept: application/vnd.github+json" \
        "https://api.github.com/repos/${REPO}/releases/tags/${TAG}" >/dev/null 2>&1; then
    echo "Release ${TAG} 已存在，請先刪除或改用其他版本號" >&2
    exit 1
fi

NOTES=${NOTES:-"台中公車 App ${VERSION}（versionCode ${VERSION_CODE}）

下載 \`${ASSET}\` 後允許「安裝未知來源」即可安裝；與舊版同一簽章，可直接覆蓋更新。"}

PAYLOAD=$(python3 - "$TAG" "$VERSION" "$NOTES" <<'PY'
import json, sys
tag, version, notes = sys.argv[1:4]
print(json.dumps({
    "tag_name": tag,
    "name": version,
    "body": notes,
    "target_commitish": "main",
    "draft": False,
    "prerelease": False,
}))
PY
)

RESPONSE=$(curl -sS -X POST \
    -H "Authorization: Bearer $TOKEN" \
    -H "Accept: application/vnd.github+json" \
    -H "Content-Type: application/json" \
    "https://api.github.com/repos/${REPO}/releases" \
    -d "$PAYLOAD")

RELEASE_ID=$(printf '%s' "$RESPONSE" | python3 -c "import json,sys; print(json.load(sys.stdin).get('id',''))")
if [ -z "$RELEASE_ID" ]; then
    echo "建立 release 失敗：$RESPONSE" >&2
    exit 1
fi

curl -sS -X POST \
    -H "Authorization: Bearer $TOKEN" \
    -H "Accept: application/vnd.github+json" \
    -H "Content-Type: application/vnd.android.package-archive" \
    "https://uploads.github.com/repos/${REPO}/releases/${RELEASE_ID}/assets?name=${ASSET}" \
    --data-binary "@${APK}" \
    | python3 -c "import json,sys; d=json.load(sys.stdin); print('附件：', d.get('browser_download_url', d))"

echo "完成：https://github.com/${REPO}/releases/tag/${TAG}"
