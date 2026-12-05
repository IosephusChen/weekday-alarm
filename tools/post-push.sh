#!/usr/bin/env bash
# 推送后的核对（2026-11-08）。
#
# 为什么要有：`tools/push.sh` 说成功，只代表 git 认为推上去了。还要确认
# 「远端 main 真的指向本地这个提交」「CI 起来了没有」。这两步原来靠手工：
# 2026-11-08 当天 fetch 连超时三次，第四次才通；而 `timeout 40 git fetch`
# 超时之后 `origin/main` 还是旧值，直接拿它比对会误报「推送失败」。
#
# 这个脚本做三件事，任何一步不成立都明说，不假装成功：
#   1. fetch 带重试（3 次 × 15 秒）；
#   2. 比对本地 HEAD 与 origin/<branch>；
#   3. 打印最近一条 CI 的 status / conclusion，并提示它属不属于本次提交。
#
# 用法：tools/post-push.sh          # 核对 main
#       tools/post-push.sh some-branch
#
# 退出码：0 一致；1 不一致；2 网络不通、无法核对。

set -u

cd "$(dirname "$0")/.." || exit 1

BRANCH="${1:-main}"
TOKEN_SH="/root/.codebuddy/skills/github-connector/scripts/get_token.sh"

local_sha=$(git rev-parse --short HEAD 2>/dev/null) || {
    echo "拿不到本地 HEAD" >&2
    exit 1
}

fetched=0
for i in 1 2 3; do
    if timeout 15 git -c http.version=HTTP/1.1 fetch --quiet origin "$BRANCH" 2>/dev/null; then
        fetched=1
        break
    fi
    echo "fetch ${i}/3 没成，等 5 秒……"
    sleep 5
done

if [ "$fetched" -ne 1 ]; then
    echo "远端未核对：fetch 三次都没通。" >&2
    echo "本地 HEAD = $local_sha。这不代表推送失败，只是现在查不到——" >&2
    echo "隔一会儿重跑本脚本，别据此再推一次。" >&2
    exit 2
fi

remote_sha=$(git rev-parse --short "origin/$BRANCH" 2>/dev/null) || remote_sha="?"
echo "本地  $local_sha"
echo "远端  $remote_sha（origin/$BRANCH）"

if [ "$local_sha" != "$remote_sha" ]; then
    echo "不一致：origin/$BRANCH（gh-proxy 镜像）还没收到这次提交。" >&2
    echo "先重跑 tools/push.sh；别手工 reset，也别改 remote。" >&2
    exit 1
fi
echo "一致（镜像 origin/$BRANCH）。"

# 2026-12-05：镜像一致不等于 GitHub 一致。
# `origin` 的 fetch 地址是 gh-proxy.com 只读镜像，它自己也要从 github.com 同步，
# 可能滞后几分钟。只比 origin/main 有两个盲区：
#   ① 镜像滞后时，本地已经推成功、镜像也追上了，看起来「一致」——其实 GitHub 侧没核过；
#   ② 镜像与 GitHub 分叉时（镜像缓存坏、或有人直接往 GitHub 推），镜像说一致也不算数。
# 这里直查 GitHub 的真实分支 SHA，作为「推上去了没有」的最终判据。
# 查不到（无 token / 网络不通）时明说「未核对」，不拿镜像结果冒充。
TOKEN_SH="${TOKEN_SH:-/root/.codebuddy/skills/github-connector/scripts/get_token.sh}"
if [ -z "${GITHUB_TOKEN:-}" ]; then
    for f in "${GITHUB_TOKEN_FILE:-}" /root/.github_token "$HOME/.github_token"; do
        if [ -n "$f" ] && [ -f "$f" ]; then
            GITHUB_TOKEN=$(tr -d '\r\n' < "$f")
            break
        fi
    done
fi
if [ -z "${GITHUB_TOKEN:-}" ] && [ -f "$TOKEN_SH" ]; then
    . "$TOKEN_SH" github >/dev/null 2>&1
fi

REPO="${REPO:-IosephusChen/weekday-alarm}"
if [ -n "${GITHUB_TOKEN:-}" ] && command -v curl >/dev/null 2>&1; then
    # --noproxy '*' + trust_env：本机代理的 TLS 隧道不稳（见 push_via_api.py 同款注释）
    api_sha=$(env -u HTTP_PROXY -u HTTPS_PROXY -u ALL_PROXY \
        timeout 25 curl -fsS --noproxy '*' \
        -H "Authorization: Bearer $GITHUB_TOKEN" \
        -H 'Accept: application/vnd.github+json' \
        "https://api.github.com/repos/$REPO/commits/$BRANCH" 2>/dev/null \
        | python3 -c 'import json,sys; print(json.load(sys.stdin).get("sha","")[:7])' 2>/dev/null)
    if [ -n "$api_sha" ]; then
        echo "GitHub  $api_sha（api.github.com 真实 $BRANCH）"
        if [ "$local_sha" != "$api_sha" ]; then
            echo "不一致：GitHub 上的 $BRANCH 不是本地这个提交。" >&2
            echo "镜像 origin/$BRANCH 说一致也不算数——以这里为准。" >&2
            echo "先确认是不是别人往 GitHub 推过（git log），再决定 pull 还是重推。" >&2
            exit 1
        fi
        echo "一致（GitHub 真实分支）。"
    else
        echo "GitHub  未核对：API 没返回（token 权限 / 网络 / 仓库名），镜像结果仅供参考" >&2
    fi
else
    echo "GitHub  未核对：没有 token 或 curl，镜像结果仅供参考" >&2
fi

if [ -z "${GITHUB_TOKEN:-}" ]; then
    # 2026-12-02：凭据只有两样、都在 $HOME（AGENTS 第三节）。原来只认 /root，本机永远读不到。
    for f in "${GITHUB_TOKEN_FILE:-}" /root/.github_token "$HOME/.github_token"; do
        if [ -n "$f" ] && [ -f "$f" ]; then
            GITHUB_TOKEN=$(tr -d '\r\n' < "$f")
            break
        fi
    done
fi
if [ -z "${GITHUB_TOKEN:-}" ] && [ -f "$TOKEN_SH" ]; then
    . "$TOKEN_SH" github >/dev/null 2>&1
fi
query_ci() {
    # 2026-12-02：推送后 CI 要几秒才创建，第一次查空是常态——由调用方重试，别再报成「token 坏了」。
    if command -v gh >/dev/null 2>&1; then
        GH_TOKEN="$GITHUB_TOKEN" timeout 25 gh run list --limit 1 \
            --json headSha,status,conclusion,workflowName \
            --jq '.[0] | "\(.workflowName) \(.headSha[0:7]) \(.status) \(.conclusion // "-")"' 2>/dev/null
    elif command -v curl >/dev/null 2>&1; then
        timeout 25 curl -fsS \
            -H "Authorization: Bearer $GITHUB_TOKEN" \
            -H 'Accept: application/vnd.github+json' \
            "https://api.github.com/repos/IosephusChen/weekday-alarm/commits/$local_sha/check-runs" 2>/dev/null \
            | python3 -c '
import json, sys
sha = sys.argv[1]
try:
    d = json.load(sys.stdin)
except Exception:
    sys.exit(0)
for r in d.get("check_runs") or []:
    print("%s %s %s/%s" % (r.get("name"), sha, r.get("status"), r.get("conclusion") or "-"))
' "$local_sha" 2>/dev/null
    fi
}

if [ -z "${GITHUB_TOKEN:-}" ]; then
    echo "CI    跳过（没有 gh 或 token）"
else
    line=""
    for i in 1 2 3; do
        line=$(query_ci)
        [ -n "$line" ] && break
        [ "$i" -lt 3 ] && sleep 5
    done
    if [ -n "$line" ]; then
        while IFS= read -r l; do echo "CI    $l"; done <<< "$line"
        case "$line" in
            *"$local_sha"*) ;;
            *) echo "      注意：这条不是 $local_sha 的——本次 CI 可能还没创建，稍后再跑一次本脚本。" ;;
        esac
    else
        echo "CI    还没创建或查不到（推送后要几秒），稍后重跑本脚本" >&2
    fi
fi
