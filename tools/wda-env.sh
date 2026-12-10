#!/usr/bin/env bash
# 构建环境，唯一出处（2026-12-02；2026-12-03 改为复用共享 toolchain-env.sh）。
#
# 分层：
#   1. 共享层：$HOME/toolchain/toolchain-env.sh —— JDK / Android SDK 指向 $HOME/toolchain，
#      所有项目/所有 agent 共用一套（放在家目录，DSH 卸载不带走）。
#      Gradle / Robolectric 缓存**不共享**：本项目用工作区 `.gradle/` 下私有的一份（每项目
#      一份，理由见 docs/恢复说明.md 第九节）；共享区那两份只给显式引用 WELD_SHARED_* 的项目。
#   2. 本项目层（本文件）：只做共享层不做的事——工作区缓存不在时，从 $HOME/.gradle 复制
#      种子到 `.gradle/`，并支持 WDA_* 覆盖做反向验证。
#
# 用法（source，不要执行）：
#   . tools/wda-env.sh      # LANG / JAVA_HOME / SDK / GRADLE_USER_HOME，纯变量，无 IO
#   wda_build_env           # 再准备缓存（工作区缓存不在时才复制种子）
#
# 覆盖：显式给了 WDA_GRADLE_HOME / WDA_ROBO_HOME 就原样用、不自愈（反向验证靠这个）；
#       WDA_SEED=0 只算路径不复制。
# 规矩：构建相关的变量只在这里定义，别的脚本不许再 export 一遍。

_wda_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# ---- 共享层：所有项目共用的工具链位置（单一出处，见 $HOME/toolchain/toolchain-env.sh）----
# 找不到这个文件（别的机器没建共享区）时不报错，下面各段会自然回退到项目内。
if [ -r "$HOME/toolchain/toolchain-env.sh" ]; then
    . "$HOME/toolchain/toolchain-env.sh"
fi

export LANG="${LANG:-C.utf8}"
export LC_ALL="${LC_ALL:-C.utf8}"

# ---- JDK / SDK：共享层没给（或本机没建共享区）时，回退项目内 .toolchain，再回退默认 ----
if [ -z "${JAVA_HOME:-}" ]; then
    for c in "$_wda_root/.toolchain/jdk25"; do
        [ -x "$c/bin/java" ] && { export JAVA_HOME="$c"; break; }
    done
    case ":$PATH:" in
        *":${JAVA_HOME:-/nonexistent}/bin:"*) ;;
        *) [ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH" ;;
    esac
fi
if [ -z "${ANDROID_HOME:-}" ] && [ -d "$HOME/toolchain/android-sdk/platforms" ]; then
    export ANDROID_HOME="$HOME/toolchain/android-sdk"
    export ANDROID_SDK_ROOT="$ANDROID_HOME"
fi

# 调用方显式设了 GRADLE_USER_HOME 也算「用户指定」，不覆盖
if [ -n "${GRADLE_USER_HOME:-}" ] && [ -z "${WDA_GRADLE_HOME:-}" ]; then
    WDA_GRADLE_HOME="$GRADLE_USER_HOME"
fi

# 复制失败就停：环境没搭好要报真错，不许静默继续（weld-account 的教训）
_wda_need() {
    cp -a "$1" "$2" && return 0
    echo "✗ 复制失败：$1 → $2" >&2
    exit 1
}

_wda_gradle_home() {
    local want="${WDA_GRADLE_HOME:-$_wda_root/.gradle/user-home}"
    [ -n "${WDA_GRADLE_HOME:-}" ] && { printf '%s\n' "$want"; return 0; }
    [ -d "$want/wrapper" ] && { printf '%s\n' "$want"; return 0; }
    [ "${WDA_SEED:-1}" = "0" ] && { printf '%s\n' "$want"; return 0; }
    echo "建 Gradle 种子缓存（wrapper + modules-2）…" >&2
    mkdir -p "$want/caches" || exit 1
    _wda_need "$HOME/.gradle/wrapper" "$want/"
    _wda_need "$HOME/.gradle/caches/modules-2" "$want/caches/"
    printf '%s\n' "$want"
}

_wda_robo_home() {
    local want="${WDA_ROBO_HOME:-$_wda_root/.gradle/robo-home}"
    [ -n "${WDA_ROBO_HOME:-}" ] && { printf '%s\n' "$want"; return 0; }
    [ -d "$want/.m2/repository/org/robolectric" ] && { printf '%s\n' "$want"; return 0; }
    [ "${WDA_SEED:-1}" = "0" ] && { printf '%s\n' "$want"; return 0; }
    echo "建 Robolectric 种子（android-all + 缓存）…" >&2
    mkdir -p "$want/.m2/repository/org" || exit 1
    _wda_need "$HOME/.m2/repository/org/robolectric" "$want/.m2/repository/org/"
    if [ -d "$HOME/.robolectric-cache" ]; then
        _wda_need "$HOME/.robolectric-cache" "$want/"
    fi
    printf '%s\n' "$want"
}

wda_build_env() {
    export WDA_GRADLE_HOME="$(_wda_gradle_home)"
    export GRADLE_USER_HOME="$WDA_GRADLE_HOME"
    export WDA_ROBO_HOME="$(_wda_robo_home)"
}
