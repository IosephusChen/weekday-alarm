#!/usr/bin/env bash
# 构建环境，唯一出处（2026-12-02）。
#
# 为什么要有它：DSH 是 workspace-write 档，`~/.gradle`、`~/.m2`、`~/.android` 都在工作区外，
# 写不进去 —— Gradle 一起手就死在 `gradle-*.zip.lck (Permission denied)`，Robolectric 报
# `Couldn't create lock file`。所以把这两处缓存放进工作区（`.gradle/` 已被 .gitignore 覆盖），
# 缺了就从 `~/.gradle` / `~/.m2` 复制一次种子（实测 465M + 635M ≈ 12 秒，只在首次或删掉后发生）。
#
# 用法（source，不要执行）：
#   . tools/wda-env.sh      # LANG / JAVA_HOME / SDK，纯变量，无 IO
#   wda_build_env           # 再准备两个缓存（可能需要复制种子）
#
# 覆盖：显式给了 WDA_GRADLE_HOME / WDA_ROBO_HOME 就原样用、不自愈（反向验证靠这个）；
#       WDA_SEED=0 只算路径不复制。
# 规矩：构建相关的变量只在这里定义，别的脚本不许再 export 一遍。

_wda_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

export LANG="${LANG:-C.utf8}"
export LC_ALL="${LC_ALL:-C.utf8}"

# JDK 优先级（2026-12-03 起共享）：$HOME/toolchain/jdk/25（所有 agent 共用）最优先；
# 回退项目内 .toolchain/jdk25、再回退旧的 ~/jdk（2026-12-03 已删，留作老环境兜底）。
# 显式给了 JAVA_HOME 就原样用。
_wda_jdk() {
    local c
    # 2026-12-03：优先共享工具链（$HOME/toolchain/jdk/25，所有 agent 共用、DSH 卸载不带走），
    # 回退项目内 .toolchain/jdk25、再回退旧的 ~/jdk。
    for c in "$HOME/toolchain/jdk/25" "$_wda_root/.toolchain/jdk25" "$HOME/jdk"; do
        [ -x "$c/bin/java" ] && { printf '%s\n' "$c"; return 0; }
    done
    return 1
}
if _J="$(_wda_jdk)"; then
    export JAVA_HOME="${JAVA_HOME:-$_J}"
    case ":$PATH:" in
        *":$JAVA_HOME/bin:"*) ;;
        *) export PATH="$JAVA_HOME/bin:$PATH" ;;
    esac
fi
# 2026-12-03：共享 Android SDK（$HOME/toolchain/android-sdk，合并了 android-36 与 android-37.2），
# 回退旧的 ~/android-sdk。
_wda_sdk() {
    local c
    for c in "$HOME/toolchain/android-sdk" "$HOME/android-sdk"; do
        [ -d "$c/platforms" ] && { printf '%s\n' "$c"; return 0; }
    done
    return 1
}
if _S="$(_wda_sdk)"; then
    export ANDROID_HOME="${ANDROID_HOME:-$_S}"
    export ANDROID_SDK_ROOT="$ANDROID_HOME"
    case ":$PATH:" in
        *":$ANDROID_HOME/platform-tools:"*) ;;
        *) export PATH="$ANDROID_HOME/platform-tools:$PATH" ;;
    esac
fi

# 调用方显式设了 GRADLE_USER_HOME 也算「用户指定」，不覆盖
if [ -n "${GRADLE_USER_HOME:-}" ] && [ -z "${WDA_GRADLE_HOME:-}" ]; then
    WDA_GRADLE_HOME="$GRADLE_USER_HOME"
fi

# 复制失败就停：环境没搭好要报真错，不许静默继续（weld-account 的教训，
# 它那边复制失败会退回原目录，让 Gradle 自己报；我们这里直接说清是哪一步）
_wda_need() {
    cp -a "$1" "$2" && return 0
    echo "✗ 复制失败：$1 → $2" >&2
    exit 1
}

_wda_gradle_home() {
    # 2026-12-03：优先共享构建缓存（$HOME/toolchain/gradle-home，两项目共用、省重复依赖），
    # 回退项目内 .gradle/user-home（旧沙箱写不进 $HOME 时的兜底）。
    local dflt="$_wda_root/.gradle/user-home"
    [ -d "$HOME/toolchain/gradle-home" ] && dflt="$HOME/toolchain/gradle-home"
    local want="${WDA_GRADLE_HOME:-$dflt}"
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
    local dflt="$_wda_root/.gradle/robo-home"
    [ -d "$HOME/toolchain/robo-home" ] && dflt="$HOME/toolchain/robo-home"
    local want="${WDA_ROBO_HOME:-$dflt}"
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