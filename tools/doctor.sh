#!/usr/bin/env bash
# 环境自检（2026-12-12）：一条命令回答「现在为什么跑不起来」。
#
# 为什么要有它：新会话要查 JDK 区间、SDK、签名密钥指纹、token、adb、GitHub 连通性，
# 这些散在 `docs/恢复说明.md` 七八节里，出问题时只能一页页翻。这里只做检查、不改任何东西。
#
# 用法：bash tools/doctor.sh     （平时走 ./wda doctor）
# 退出码：0 = 没有硬故障；1 = 有（JDK 不可用 / SDK 缺失 / 密钥指纹不对）
set -uo pipefail

cd "$(dirname "$0")/.."
ROOT=$(pwd)
fail=0
warn=0

ok()   { printf '  ok   %s\n' "$*"; }
warnf(){ printf '  !!   %s\n' "$*"; warn=$((warn+1)); }
bad()  { printf '  FAIL %s\n' "$*"; fail=$((fail+1)); }

echo "== 环境自检 =="

# ---- JDK：必须是 Gradle 9.9.3 能用的区间 -----------------------------------
. "$ROOT/tools/jdk-range.sh"
jdk="${JAVA_HOME:-}"
if [ -z "$jdk" ] || [ ! -x "$jdk/bin/java" ]; then
    for d in "$HOME/toolchain/jdk"/*/; do
        [ -x "${d%/}/bin/java" ] && jdk="${d%/}" && break
    done
fi
if [ -n "$jdk" ] && [ -x "$jdk/bin/java" ]; then
    major=$(env -u JAVA_TOOL_OPTIONS "$jdk/bin/java" -version 2>&1 | head -1 \
        | sed -E 's/.*"([0-9]+)[."].*/\1/')
    if [[ "$major" =~ ^[0-9]+$ ]] && (( major >= JDK_MIN && major <= JDK_MAX )); then
        ok "JDK $major（$jdk），要求在 $JDK_MIN~$JDK_MAX"
    else
        bad "JDK ${major:-未知}（$jdk），要求 $JDK_MIN~$JDK_MAX —— 先跑 bash tools/setup-env.sh"
    fi
else
    bad "找不到 JDK（JAVA_HOME 空且 ~/toolchain/jdk 下没有）—— 跑 bash tools/setup-env.sh"
fi

# ---- Android SDK / adb ------------------------------------------------------
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -z "$sdk" ] && [ -d "$HOME/toolchain/android-sdk/platforms" ] \
    && sdk="$HOME/toolchain/android-sdk"
if [ -n "$sdk" ] && [ -d "$sdk/platforms" ]; then
    ok "ANDROID_HOME $sdk（platforms $(ls -1 "$sdk/platforms" 2>/dev/null | wc -l) 个）"
else
    bad "找不到 Android SDK（ANDROID_HOME 空且 ~/toolchain/android-sdk 不存在）"
fi
adb="$(command -v adb || true)"
[ -z "$adb" ] && [ -x "$HOME/toolchain/android-sdk/platform-tools/adb" ] \
    && adb="$HOME/toolchain/android-sdk/platform-tools/adb"
if [ -n "$adb" ]; then
    ok "adb $adb"
else
    warnf "没找到 adb（不出包不影响；真机测试要它）"
fi

# ---- Gradle 种子缓存 --------------------------------------------------------
if [ -d "$ROOT/.gradle/user-home/wrapper" ]; then
    ok "Gradle 缓存 .gradle/user-home（$(du -sh "$ROOT/.gradle" 2>/dev/null | cut -f1)）"
else
    warnf "Gradle 缓存还没铺（首次 ./wda test 会自动建，约几分钟）"
fi

# ---- 签名密钥：指纹不对等于不能出包 ----------------------------------------
# 期望指纹只从 fetch-keys.sh 读，不在本文件抄第二份。
EXPECTED=$(grep -m1 "^EXPECTED_FP=" "$ROOT/tools/fetch-keys.sh" | cut -d"'" -f2)
# storeFile / 口令优先按仓库里的 keystore.properties；没有（新机器还没落位）再看 ~/keys
PROPS="$ROOT/keystore.properties"
[ -f "$PROPS" ] || PROPS="$HOME/keys/keystore.properties"
ks=$(grep -m1 '^storeFile=' "$PROPS" 2>/dev/null | cut -d= -f2-)
[ -n "$ks" ] || ks="$HOME/keys/weekdayalarm-release.jks"
if [ -f "$ks" ]; then
    if [ -n "$EXPECTED" ] && command -v keytool >/dev/null 2>&1; then
        got=$(keytool -list -v -keystore "$ks" -storepass "$(grep -m1 '^storePassword=' "$PROPS" 2>/dev/null | cut -d= -f2-)" \
                2>/dev/null | grep -m1 "SHA256:" | sed 's/.*SHA256: //' | tr -d ':' | tr 'A-F' 'a-f')
        if [ "$got" = "$EXPECTED" ]; then
            ok "签名密钥 $ks，指纹 ${EXPECTED:0:8}…${EXPECTED: -6}"
        else
            bad "签名密钥指纹不对（得到 ${got:0:8}…，应为 ${EXPECTED:0:8}…）—— 别出包，先核对"
        fi
    else
        warnf "签名密钥在，但没有 keytool 或读不到期望指纹，跳过核对"
    fi
else
    bad "缺签名密钥 $ks —— 出包前先 bash tools/fetch-keys.sh"
fi

# ---- GitHub token（只报在不在，不打印内容） --------------------------------
if [ -r "$HOME/.github_token" ] && [ -s "$HOME/.github_token" ]; then
    ok "GitHub token ~/.github_token 可读（内容不显示）"
else
    warnf "没有 ~/.github_token —— 推送会失败；可试 ~/keys/github-token.txt"
fi

# ---- git 身份 / 分支 / 远端 ------------------------------------------------
uname_=$(git config user.name 2>/dev/null || true)
umail=$(git config user.email 2>/dev/null || true)
if [ -n "$uname_" ] && [ -n "$umail" ]; then
    ok "git 身份 $uname_ <$umail>"
else
    warnf "git 身份不全，提交会失败：git config user.name / user.email"
fi
branch=$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo "?")
origin=$(git remote get-url origin 2>/dev/null || true)
[ -n "$origin" ] && ok "分支 $branch，origin $origin" \
    || warnf "分支 $branch，但没配 origin"

# ---- 网络：直连 git 常断，API 通不通决定推 / 查能否干活 --------------------
code=$(curl -s --max-time 8 --noproxy '*' -o /dev/null -w '%{http_code}' https://api.github.com 2>/dev/null || true)
if [ "$code" = "200" ]; then
    ok "api.github.com 直连 200"
else
    code2=$(curl -s --max-time 8 -o /dev/null -w '%{http_code}' https://api.github.com 2>/dev/null || true)
    if [ "$code2" = "200" ]; then
        warnf "直连不通但走代理 200 —— 推送用 ./wda pushapi"
    else
        warnf "api.github.com 都不通（直连 $code / 默认 ${code2:-超时}）—— 稍后再试，或用 ./wda pushapi"
    fi
fi

# ---- 设备（连不上不算故障：不出包也能干活） --------------------------------
if [ -n "$adb" ]; then
    devs=$("$adb" devices 2>/dev/null | awk 'NR>1 && NF {print}' | wc -l | tr -d ' ')
    if [ "$devs" -gt 0 ]; then
        ok "adb 设备 $devs 台"
    else
        warnf "adb 没连设备（真机测试才需要；无线调试锁屏会断，需重新 pair）"
    fi
fi

echo
if [ "$fail" -eq 0 ] && [ "$warn" -eq 0 ]; then
    echo "结论：可以开工"
elif [ "$fail" -eq 0 ]; then
    echo "结论：可以开工（$warn 条提醒）"
else
    echo "结论：有 $fail 项硬故障、$warn 条提醒，先按上面的提示修"
fi
exit $(( fail > 0 ? 1 : 0 ))
