#!/bin/bash
# 打包 + 发布到 GitHub Release。
# 用法: bash publish.sh <版本号> <versionCode> [更新说明]
# 例:   bash publish.sh 0.2.0 2 "新增 xx 功能"
set -euo pipefail
cd "$(dirname "$0")"

VERSION="${1:?需要版本号，例如 0.1.0}"
CODE="${2:?需要 versionCode，例如 1}"
NOTES="${3:-}"

REPO=zqy520150/-
TAG="v${VERSION}"
TOK_FILE=/root/.dsh/secrets/gh502
APK="dist/ZombiesAndEmpire-${VERSION}.apk"

if [ ! -f "$TOK_FILE" ]; then
  echo "缺少 token：$TOK_FILE"; exit 1
fi
TOK=$(cat "$TOK_FILE")

bash build.sh "$VERSION" "$CODE"
if [ ! -f "$APK" ]; then echo "没有找到安装包：$APK"; exit 1; fi

python3 - "$TOK" "$REPO" "$TAG" "$NOTES" "$APK" <<'PY'
import json, os, sys, urllib.request, urllib.error

tok, repo, tag, notes, apk = sys.argv[1:6]
name = os.path.basename(apk)
api = "https://api.github.com/repos/" + repo
hdrs = {"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json",
        "User-Agent": "zombie-empire-publish", "Content-Type": "application/json"}

def req(url, method="GET", data=None, headers=None):
    r = urllib.request.Request(url, data=data, method=method, headers=headers or hdrs)
    return urllib.request.urlopen(r, timeout=30)

try:
    with req(api + "/releases/tags/" + tag) as r:
        rel = json.load(r)
except urllib.error.HTTPError as e:
    if e.code != 404:
        raise
    body = {
        "tag_name": tag,
        "target_commitish": "main",
        "name": "僵尸与帝国 " + tag,
        "body": notes or "更新内容见安装包",
        "draft": False,
        "prerelease": False,
    }
    with req(api + "/releases", "POST", json.dumps(body).encode()) as r:
        rel = json.load(r)
    print("Release 创建成功:", rel.get("html_url"))

existing = [a for a in rel.get("assets", []) if a.get("name") == name]
if existing:
    print("Release 资源已存在，跳过上传:", existing[0].get("browser_download_url"))
else:
    upload = rel.get("upload_url", "")
    upload = upload.split("{")[0]
    data = open(apk, "rb").read()
    up_hdrs = {"Authorization": "Bearer " + tok, "Accept": "application/vnd.github+json",
               "Content-Type": "application/vnd.android.package-archive",
               "User-Agent": "zombie-empire-publish"}
    r = urllib.request.Request(upload + "?name=" + name, data=data, method="POST", headers=up_hdrs)
    with urllib.request.urlopen(r, timeout=300) as resp:
        d = json.load(resp)
    print("上传完成:", d.get("name"), d.get("size"), "bytes")
    print("下载地址:", d.get("browser_download_url"))

# 更新 release 说明（如果重新发布同 tag）
try:
    with req(api + "/releases/" + str(rel["id"]), "PATCH",
             json.dumps({"body": notes or rel.get("body", "更新内容见安装包")}).encode()) as r:
        pass
except Exception as e:
    print("更新说明失败（不影响安装包）：", e)
print("发布完成:", tag)
PY
