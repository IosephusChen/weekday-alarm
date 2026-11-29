#!/usr/bin/env bash
# 取发布签名密钥并落位（2026-11-09；2026-11-30 加本地来源，NAS 退场后默认走它）。
#
# 背景：签名密钥不能进仓库（公开仓库等于公开），也不能靠"每次让用户贴一遍"——
# 密钥是 4KB 二进制，粘贴不可行。这份密钥只在两处存在：NAS 的共享目录 keys/，
# 以及本机的 $HOME/keys（2026-11-30 起的本地副本，chmod 600）。
#
# 它做三件事，任何一步不对就退出非零：
#   1. 把 keystore.properties 拉到仓库根（build.gradle 就读这里）
#   2. 按 properties 里的 storeFile 找到 .jks；本地来源下把 storeFile 改写成绝对路径
#   3. 用 keytool 读证书 SHA-256，与写死的期望值比对
#
# 第 3 步是这套流程的核心防线：拿错文件、传了个旧密钥、目录里被换成别的包，
# 前面都不会报错，只有指纹对不上。指纹不对就**停**，别继续出包——用错密钥签的
# 包发出去，全体已装用户必须卸载重装才能升级。
#
# 用法：
#   tools/fetch-keys.sh                     # 有 NAS 凭据走 NAS，没有就从 $HOME/keys 取
#   tools/fetch-keys.sh --from-dir=<dir>    # 明确指定本地密钥目录
set -euo pipefail

cd "$(dirname "$0")/.."
REPO_ROOT=$(pwd)

# 证书指纹（SHA-256，小写无冒号）。这是 v1.0.0 起那把正式密钥的身份，
# 2026-10-27 换证时定的。它变了就意味着「换了签名」这件事真的发生了。
EXPECTED_FP='d417fb1f9687d7ecf5f84fa469ae948d6a7dbafc7c12b994f8b0158c45bdb126'

FROM_DIR=""
for arg in "$@"; do
    case "$arg" in
        --from-dir=*) FROM_DIR="${arg#*=}" ;;
        -h|--help)    sed -n '3,22p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
        *)            echo "未知参数：$arg（用 -h 看用法）" >&2; exit 2 ;;
    esac
done

keys_dir='keys'
props_local='keystore.properties'

# 2026-11-30：WebDAV 退场后 NAS 不再是必经之路。没有凭据就直接用本地副本，
# 免得每个新会话都卡在「先向用户要 NAS 账号」这一步上。
nas_ready=0
if { [ -f /root/.nas_credentials ] || { [ -n "${NAS_USER:-}" ] && [ -n "${NAS_PASS:-}" ]; }; } \
    && { [ -f /root/.nas_url ] || [ -n "${NAS_BASE:-}" ]; }; then
    nas_ready=1
fi
if [ -z "$FROM_DIR" ] && [ "$nas_ready" -eq 0 ]; then
    if [ -d "$HOME/keys" ]; then
        FROM_DIR="$HOME/keys"
    else
        echo "FAIL 没有 NAS 凭据，也没有 $HOME/keys —— 用 --from-dir=<dir> 指定密钥目录" >&2
        exit 1
    fi
fi

echo "== 取签名材料 =="
if [ -n "$FROM_DIR" ]; then
    echo "  来源：$FROM_DIR（本地）"
    [ -f "$FROM_DIR/keystore.properties" ] \
        || { echo "FAIL $FROM_DIR/keystore.properties 不存在" >&2; exit 1; }
    cp "$FROM_DIR/keystore.properties" "$props_local"
    chmod 600 "$props_local"

    store_rel=$(sed -n 's/^storeFile=//p' "$props_local" | tr -d '\r')
    if [ -z "$store_rel" ]; then
        echo "FAIL $props_local 里没有 storeFile" >&2
        exit 1
    fi
    store_name=$(basename "$store_rel")
    store_abs="$FROM_DIR/$store_name"
    [ -f "$store_abs" ] \
        || { echo "FAIL $store_abs 不存在（目录里没有 $store_name）" >&2; exit 1; }

    # 绝对路径写回配置：构建时不再依赖仓库上一级的相对路径，也不往仓库外写副本
    python3 - "$props_local" "$store_abs" <<'PY'
import re, sys
path, jks = sys.argv[1], sys.argv[2]
text = open(path, encoding='utf-8').read()
text = re.sub(r'^storeFile=.*$', 'storeFile=' + jks, text, flags=re.M)
open(path, 'w', encoding='utf-8').write(text)
PY
    chmod 600 "$props_local"
else
    echo "  来源：NAS $keys_dir/"
    tools/nas.sh get "$keys_dir/keystore.properties" "$props_local"
    chmod 600 "$props_local"

    store_rel=$(sed -n 's/^storeFile=//p' "$props_local" | tr -d '\r')
    if [ -z "$store_rel" ]; then
        echo "FAIL $props_local 里没有 storeFile" >&2
        exit 1
    fi

    # build.gradle 用 rootProject.file(storeFile) 解析，等价于「相对仓库根」。
    # 这里刻意用同一种解析方式，避免两边对不上（曾经因为相对 app/ 还是仓库根踩过）。
    store_abs=$(cd "$REPO_ROOT" && python3 -c "import os,sys;print(os.path.abspath(sys.argv[1]))" "$store_rel")
    store_name=$(basename "$store_rel")

    tools/nas.sh get "$keys_dir/$store_name" "$store_abs"
    chmod 600 "$store_abs"
fi

echo "== 校验指纹 =="
store_pass=$(sed -n 's/^storePassword=//p' "$props_local" | tr -d '\r')
alias_name=$(sed -n 's/^keyAlias=//p' "$props_local" | tr -d '\r')
actual_fp=$(keytool -list -v -keystore "$store_abs" -storepass "$store_pass" -alias "$alias_name" 2>/dev/null \
    | sed -n 's/.*SHA256: //p' | tr -d ':' | tr 'A-Z' 'a-z')

if [ "$actual_fp" != "$EXPECTED_FP" ]; then
    echo "FAIL 证书指纹不匹配" >&2
    echo "  期望: $EXPECTED_FP" >&2
    echo "  实际: ${actual_fp:-<读不到>}" >&2
    echo "  用这把密钥签出来的包没法覆盖安装，停在这里。" >&2
    exit 1
fi

echo "  OK sha256=${actual_fp:0:8}…${actual_fp: -6}"
echo "  密钥: $store_abs"
echo "  配置: $REPO_ROOT/$props_local"
echo
echo "接下来：tools/release.sh 出包；包在 $REPO_ROOT/../打工人闹钟-v<版本>.apk。"