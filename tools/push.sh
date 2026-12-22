#!/usr/bin/env bash
# 推 main（2026-11-08）。
#
# 为什么要有这个脚本：沙箱出口到 github.com 会间歇性卡死——同一分钟里
# `git ls-remote` 一次 40 秒超时、一次 0.97 秒成功，连网页首页也量到
# 11 秒 / 13 秒 / 直接超时。换协议、换 DNS 都治不了，唯一稳定有效的做法
# 就是重试；而每次手工重试都要人判断「是不是该再试一次」，白等两分钟。
#
# 2026-11-08 补两件事（当天实测：3 次重试全卡在 136 秒，共 6 分 48 秒白等）：
#   1. 前置探测：8~10 秒连不上就直接退出，不消耗 3 次重试；
#   2. 单次上限：每次 push 包 `timeout`，最长 45 秒，截断那种「卡两分多钟」。
# 最坏耗时从 6m53s 降到约 2m30s。探测走 git 自己的 HTTP 栈而不是 curl：
# 当天实测 curl 200 / 0.8s 而 git 136 秒超时，curl 会给出假阳性。
#
# 2026-11-13 修一个「假成功」：以前推的是本地的 `main` 这个 ref，而沙箱里的
# 工作分支常是 `trae/agent-xxx`——提交都落在当前分支，`main` 停在旧提交，
# 于是脚本打印「push 成功」而远端一条没变（当天连犯两次，还先建了 Release 与
# tag，指向一个不在 main 上的提交）。现在推的是 `HEAD:refs/heads/<branch>`，
# 并在推送成功后自动跑 tools/post-push.sh 核对远端 SHA，对不上就 exit 1。
#
# 用法：
#   tools/push.sh              # 把当前 HEAD 推到远端 main
#   tools/push.sh some-branch  # 推到别的分支（同样推 HEAD）
#   PUSH_TRIES=5 tools/push.sh # 改重试次数（默认 3）
#   PUSH_CONNECT_TIMEOUT=60 tools/push.sh # 改单次上限（默认 45 秒）
#
# 依赖：GITHUB_TOKEN，没有就现取（取 token 的脚本见 AGENTS.md）。
# 注意 source 那个脚本时不能接管道，否则 export 带不回来。

set -u

cd "$(dirname "$0")/.." || exit 1

BRANCH="${1:-main}"
TRIES="${PUSH_TRIES:-3}"
LIMIT="${PUSH_CONNECT_TIMEOUT:-45}"
PROBE_LIMIT="${PUSH_PROBE_TIMEOUT:-10}"
REPO="IosephusChen/weekday-alarm"
TOKEN_SH="/root/.codebuddy/skills/github-connector/scripts/get_token.sh"
# 2026-11-08 加：优先用长期 PAT，connector 只做兜底。
# connector 发的是 GitHub App 用户令牌（ghu_ 开头），GitHub 规定最多活 8 小时，
# 到期必须用户再点一次授权——发版发到一半发现 401、回头找人点授权，就是这么来的。
# 用户自建的 fine-grained PAT 不过期，存在仓库外面（600，不进 git），脚本先读它。
# 2026-12-05：原来只认 /root/.github_token，本机（NAS）没有那个文件，直接跑就失败——
# 只有经过 tools/wda 才跑得起来（它先补了 env），那是隐式依赖：谁在 wda 外面直接调
# 这个脚本、或 wda 的 env 段被改动，就踩同一个坑。
# 改成与 post-push.sh / ship.sh / handoff.sh 同一形态：显式指定 → /root → $HOME，
# 凭据的唯一出处是 $HOME/.github_token（AGENTS.md 第二节），/root 那份只是老环境兼容。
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
if [ -z "${GITHUB_TOKEN:-}" ]; then
    echo "拿不到 GITHUB_TOKEN。" >&2
    echo "  长期做法：把 fine-grained PAT 存到 \$HOME/.github_token（chmod 600），脚本会优先读它" >&2
    echo "  临时做法：在 CodeBuddy 里重新授权 GitHub connector（令牌只有 8 小时）" >&2
    exit 1
fi

URL="https://${GITHUB_TOKEN}@github.com/${REPO}.git"

# 推之前先把本地那个分支对齐到 HEAD，否则「推的是哪个提交」会跟人的直觉对不上。
# 只做快进式的对齐（本地分支是 HEAD 的祖先 = 只是落后），分叉时一律停下：
# 那种情况说明另一头有本机没有的提交，该先 pull --rebase，不该由脚本替你决定。
if git show-ref --verify --quiet "refs/heads/${BRANCH}"; then
    if [ "$(git rev-parse "refs/heads/${BRANCH}")" != "$(git rev-parse HEAD)" ]; then
        if git merge-base --is-ancestor "refs/heads/${BRANCH}" HEAD; then
            echo "本地 ${BRANCH} 落后于 HEAD（$(git rev-parse --short "refs/heads/${BRANCH}") → $(git rev-parse --short HEAD)），已对齐"
            git branch -f "$BRANCH" HEAD
        else
            echo "本地 ${BRANCH} 与 HEAD 分叉：${BRANCH} 上有 HEAD 里没有的提交。" >&2
            echo "先 git pull --rebase（或合并）把它接上，别直接推——否则那些提交会被推丢。" >&2
            exit 3
        fi
    fi
fi

# 前置探测：只读一个分支，比 push 轻。探不通说明出口这会儿是坏的，
# 再 push 三次也是白等——直接让人隔一会儿重跑。
# 2026-11-14：探测之前先扫隐私。仓库是 public，凭据/邮箱一旦 push 就等于公开；
# 当天之前的 NAS 口令、个人邮箱、NAS 账号都是这么漏出去的。命中就不推。
echo
if ! python3 tools/check_privacy.py; then
    echo "隐私扫描未通过，已停止推送（远端未做任何改动）。" >&2
    exit 4
fi

if ! timeout "$PROBE_LIMIT" git -c http.version=HTTP/1.1 \
        ls-remote --heads "$URL" "$BRANCH" >/dev/null 2>&1; then
    echo "出口暂时不通：${PROBE_LIMIT} 秒内没连上 github.com。" >&2
    echo "这不是项目问题，也不是配置问题——隔 20 秒再跑一次本脚本即可。" >&2
    echo "（本次没有消耗推送重试；远端未做任何改动。）" >&2
    exit 2
fi

for i in $(seq 1 "$TRIES"); do
    out="$(mktemp)"
    start=$(date +%s)
    echo "push ${BRANCH} 第 ${i}/${TRIES} 次 ……"
    # HTTP/1.1 + 低速阈值：默认 HTTP/2 走 github.com:443 常在握手阶段挂住，
    # 卡两分多钟才报 Failed to connect；1.1 大多一秒过。
    # `-k 5`：TERM 之后 5 秒还不退就 KILL。git 卡在内核 connect 时收 TERM 不响应，
    # 只写 `timeout 45` 会一直等下去（2026-11-08 实测：脚本挂住，一行输出后没了）。
    timeout -k 5 "$LIMIT" git -c http.version=HTTP/1.1 \
            -c http.lowSpeedLimit=1000 -c http.lowSpeedTime=20 \
            push "$URL" "HEAD:refs/heads/${BRANCH}" >"$out" 2>&1
    rc=$?
    spent=$(( $(date +%s) - start ))
    if [ "$rc" -eq 0 ]; then
        echo "push 成功（第 ${i} 次，${spent}s）"
        rm -f "$out"
        # git 说推成功只代表它认为发出去了。再核对一次远端的 SHA——
        # 2026-11-13 就是因为少了这一步，「推了旧 ref 但打印成功」连过两次。
        echo
        bash "$(dirname "$0")/post-push.sh" "$BRANCH"
        exit $?
    fi
    if [ "$rc" -eq 124 ]; then
        echo "  超时：${LIMIT}s 内没推完，已截断（旧版会干等 136s）"
    else
        # 过滤掉带 token 的那行（To https://***@github.com/…），剩下的才是失败原因
        grep -v "@github\.com" "$out" | tail -3
        echo "  第 ${i} 次用了 ${spent}s"
    fi
    rm -f "$out"
    [ "$i" -lt "$TRIES" ] && sleep 3
done

echo "push 失败：${TRIES} 次都没成。别改配置，先隔几秒再跑一次；" >&2
echo "连续两次如此再走 tools/push_via_api.py（见 AGENTS.md 第二节）。" >&2
exit 1
