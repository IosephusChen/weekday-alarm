#!/usr/bin/env bash
# 最新安装包信息（2026-12-12）：大小 / MD5 / SHA-256 / 签名指纹 / 版本号，一条命令看全。
#
# 为什么要有它：每次出包后都要手敲 md5sum、apksigner verify、对一下 build.gradle。
# 签名那一步尤其不能省——缺密钥时 assembleRelease 会落到 debug 签名，包看着正常、
# 装到别人手机上却报「应用未安装」。
#
# 用法：
#   bash tools/apk-info.sh             # apk/ 里最新的那个
#   bash tools/apk-info.sh <包.apk>    # 指定包
set -uo pipefail

cd "$(dirname "$0")/.."
ROOT=$(pwd)
DIR="$ROOT/apk"

if [ $# -gt 0 ]; then
    APK="$1"
else
    # 按修改时间取最新；带空格的中文文件名不能用 for 循环拆
    APK=$(ls -t "$DIR"/*.apk 2>/dev/null | head -1 || true)
fi
if [ -z "${APK:-}" ] || [ ! -f "$APK" ]; then
    echo "apk/ 里没有安装包。先出包：./wda release（或 ./wda ship）"
    exit 1
fi

CODE=$(grep -m1 'versionCode' app/build.gradle | tr -dc '0-9')
NAME=$(grep -m1 'versionName' app/build.gradle | sed 's/.*"\(.*\)".*/\1/')
SIZE=$(stat -c %s "$APK")
MD5=$(md5sum "$APK" | cut -d' ' -f1)
SHA=$(sha256sum "$APK" | cut -d' ' -f1)

echo "== 安装包 =="
echo "  文件    ${APK#"$ROOT"/}"
echo "  版本    v$NAME / $CODE（按 build.gradle）"
echo "  大小    $(printf '%s' "$SIZE" | sed ':a;s/\B[0-9]\{3\}\>/,&/;ta') 字节"
echo "  MD5     $MD5"
echo "  SHA-256 $SHA"

# 签名：SDK 的 build-tools 里找 apksigner，取最高版本
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/toolchain/android-sdk}}"
AS=$(ls -1 "$SDK"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)
if [ -n "$AS" ]; then
    certs=$("$AS" verify --print-certs "$APK" 2>/dev/null | grep -m1 "SHA-256 digest" | sed 's/.*digest: //')
    dn=$("$AS" verify --print-certs "$APK" 2>/dev/null | grep -m1 "certificate DN" | sed 's/.*DN: //')
    if [ -n "$certs" ]; then
        echo "  签名    ${certs:0:8}…${certs: -6}（$dn）"
        EXPECTED=$(grep -m1 "^EXPECTED_FP=" "$ROOT/tools/fetch-keys.sh" | cut -d"'" -f2)
        if [ -n "$EXPECTED" ] && [ "$certs" != "$EXPECTED" ]; then
            echo "          !! 不是正式密钥（应为 ${EXPECTED:0:8}…）—— 别发这个包"
        fi
    else
        echo "  签名    读不到（apksigner 失败）"
    fi
else
    echo "  签名    找不到 apksigner（$SDK/build-tools/*/apksigner）"
fi

MAPPING="$DIR/mapping-v$NAME.txt"
[ -f "$MAPPING" ] && echo "  mapping ${MAPPING#"$ROOT"/}（$(stat -c %s "$MAPPING") 字节）" \
    || echo "  mapping 没有 mapping-v$NAME.txt（出包时会一起复制）"