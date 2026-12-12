#!/usr/bin/env bash
# 真机操作入口（2026-12-12）：devices / install / logcat / shot / pull / dumpsys。
#
# 为什么要有它：adb 在 ~/toolchain/android-sdk/platform-tools，不在 PATH；真机验收时
# 每次拼全路径容易敲错。这里只做**薄转发**：参数原样交给 adb，输出原样打出来，不做
# 过滤、不改写——adb 的输出本身就是证据，包一层就容易把真错误变成 CLI 的错。
#
# 用法：
#   ./wda device devices               # 列设备（含无线调试那台）
#   ./wda device install [包.apk]      # 默认装 apk/ 里最新的；覆盖安装 -r
#   ./wda device logcat [参数…]        # 原样转发，例如 logcat -s AlarmService
#   ./wda device shot [文件]           # 截屏到文件，默认 screenshot-<时间>.png
#   ./wda device pull <远端> [本地]
#   ./wda device dumpsys <服务>        # 例如 dumpsys alarm / dumpsys package
set -uo pipefail

cd "$(dirname "$0")/.."
ROOT=$(pwd)

ADB="$(command -v adb || true)"
[ -z "$ADB" ] && [ -x "$HOME/toolchain/android-sdk/platform-tools/adb" ] \
    && ADB="$HOME/toolchain/android-sdk/platform-tools/adb"
if [ -z "$ADB" ]; then
    echo "找不到 adb（PATH 与 ~/toolchain/android-sdk/platform-tools 都没有）" >&2
    exit 1
fi

usage() {
    sed -n '9,14p' "$0" | sed 's/^# \{0,1\}//'
}

cmd="${1:-help}"
[ $# -gt 0 ] && shift || true

case "$cmd" in
    devices) exec "$ADB" devices -l ;;
    install)
        apk="${1:-}"
        shift || true
        if [ -z "$apk" ]; then
            apk=$(ls -t "$ROOT"/apk/*.apk 2>/dev/null | head -1 || true)
            [ -z "$apk" ] && { echo "apk/ 里没有包：先 ./wda release" >&2; exit 1; }
        fi
        echo "安装 ${apk#"$ROOT"/}"
        exec "$ADB" install -r "$apk" "$@"
        ;;
    logcat)
        # 只给一句提醒：真机验收常需要「从现在开始」的日志，默认 -T 当前时间太绕，
        # 参数完全透传，让调用方自己决定。
        exec "$ADB" logcat "$@"
        ;;
    shot)
        out="${1:-screenshot-$(date +%Y%m%d-%H%M%S).png}"
        shift || true
        "$ADB" exec-out screencap -p > "$out"
        if [ -s "$out" ]; then
            echo "已截屏 $out（$(stat -c %s "$out") 字节）"
        else
            rm -f "$out"
            echo "截屏失败：设备没连上或 screencap 被拒" >&2
            exit 1
        fi
        ;;
    pull)
        [ $# -ge 1 ] || { usage >&2; exit 2; }
        exec "$ADB" pull "$@"
        ;;
    dumpsys)
        [ $# -ge 1 ] || { usage >&2; exit 2; }
        exec "$ADB" shell dumpsys "$@"
        ;;
    help|-h|--help) usage ;;
    *)
        printf '未知设备命令：%s\n\n' "$cmd" >&2
        usage >&2
        exit 2
        ;;
esac