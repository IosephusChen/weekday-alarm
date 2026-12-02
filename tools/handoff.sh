#!/usr/bin/env bash
#
# 一条命令看当前实况（2026-11-08）。
#
# 为什么要有它：交接条让人「读这几行」，但规则和状态散在 AGENTS / PLAN / 项目状态
# 三份几百行的文件里，新会话要自己翻。这里合成一条输出——
# HEAD、远端差多少、版本、清单进度、交接条原文、上次测试、工作区干不干净。
#
# 数据来源只有两处：git（现查）与 tools/check_version.py --stats（清单统计，
# 与 CI 同一个实现）。测试条数读 test-results/*.xml，不写死——写死的数字必漂。
#
# 用法：
#   bash tools/handoff.sh
#
# 不做的：不 pull、不 fetch 到本地分支、不改任何文件。取不到远端就直说。

set -uo pipefail

cd "$(dirname "$0")/.." || exit 1

row() { printf '  %-10s %s\n' "$1" "$2"; }

echo "== 交接快照 $(date '+%Y-%m-%d %H:%M') =="

branch=$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo "?")
dirty=$(git status --porcelain | wc -l | tr -d ' ')
head_subject=$(git log -1 --format=%s 2>/dev/null || echo "")

# 2026-11-14：平台会把工作区切到它自己的快照分支 trae/agent-*，或把 HEAD 停在
# "feat: update workspace" 这个快照提交上。之前只打印分支名，新会话看不出该切走。
snapshot=""
if [ "$branch" != "main" ]; then
    snapshot="当前分支是 $branch（不是 main）"
fi
if [ "$head_subject" = "feat: update workspace" ]; then
    snapshot="${snapshot:+$snapshot；}HEAD 是平台快照提交 feat: update workspace"
fi
if [ -n "$snapshot" ]; then
    echo "!! $snapshot —— 立刻 git checkout main，别在这个提交上干活"
fi

row "提交" "$(git log --oneline -1)"
if [ "$dirty" -eq 0 ]; then
    row "分支" "$branch（工作区干净）"
else
    row "分支" "$branch（工作区有 $dirty 个未提交改动）"
fi

code=$(sed -n 's/.*versionCode \([0-9][0-9]*\).*/\1/p' app/build.gradle | head -1)
name=$(sed -n 's/.*versionName "\([^"]*\)".*/\1/p' app/build.gradle | head -1)
row "版本" "v$name / $code"

# 2026-11-09：凭据是比密钥更早的一道门。新会话没凭据时 push 不了、NAS 也连不上，
# 而 handoff 原来只报密钥——读到「密钥不在」会顺手去 fetch-keys，可 fetch-keys
# 自己也要 NAS 凭据，于是卡在一个说不清的错上。两个都报，缺哪个指哪条路。
NAS_RETIRED=0
if { [ -f /root/.nas_credentials ] || { [ -n "${NAS_USER:-}" ] && [ -n "${NAS_PASS:-}" ]; }; } \
    && { [ -f /root/.nas_url ] || [ -n "${NAS_BASE:-}" ]; }; then
    NAS_OK=1; nas_desc="NAS 有"
elif [ -f /root/.nas_credentials ] || { [ -n "${NAS_USER:-}" ] && [ -n "${NAS_PASS:-}" ]; }; then
    NAS_OK=0; nas_desc="NAS 缺地址"
else
    # 2026-11-30：WebDAV 退场。完全没凭据不再是「缺」，而是「本地模式」——密钥走 $HOME/keys
    NAS_OK=0; NAS_RETIRED=1; nas_desc="NAS 已退场（本地 keys/）"
fi

# 2026-11-15：两个文件都在 ≠ 地址给对了。BASE 指到 WebDAV 根（…/dav）时 ping 回 207、
# keys/ 却是 404，上面会误报「NAS 有」，下面又写「能推能取密钥」，把下一个会话骗去
# fetch-keys 才失败。补一次只读探测：404 = 层级不对、401 = 凭据不对，两者分开报；
# 超时 / 000 / 取不到一律当作没查到，不改结论、不挡其余输出（交接快照是只读的）。
#
# 超时口径（2026-11-15 二修）：外层 timeout 必须留足余量，且要把 nas.sh 内 curl 的
# 超时压到外层以内。原来外层 8s < curl 的 connect 10s，NAS 挂起时 curl 还没返回就被
# 外层杀掉、只拿到空串，于是「层级不对」被当成「没查到」放过。现在内层 3s/6s、
# 外层 12s，curl 会自己带回 000，不会留空串。
NAS_ADDR_BAD=0
NAS_CRED_BAD=0
if [ "$NAS_OK" -eq 1 ]; then
    keys_code=$(NAS_PING_CONNECT=3 NAS_PING_MAX=6 timeout 12 \
        bash tools/nas.sh ping-keys 2>/dev/null || true)
    case "$keys_code" in
        404) NAS_ADDR_BAD=1 ;;
        401) NAS_CRED_BAD=1 ;;
    esac
fi

# 2026-11-13：沙箱重置后 /root/.github_token 会没，但 gh 的登录态当时还在。
# 2026-11-14 又实测登录态也不一定保留——两种都算「有」，都不在才报缺。
if [ -f /root/.github_token ] || [ -f "$HOME/.github_token" ] \
    || [ -n "${GITHUB_TOKEN:-}" ] || [ -n "${GH_TOKEN:-}" ]; then
    GH_OK=1; gh_desc="GitHub 有"
elif command -v gh >/dev/null 2>&1 && gh auth token >/dev/null 2>&1; then
    GH_OK=1; gh_desc="GitHub 走 gh 登录态（无 token 文件也够）"
else
    GH_OK=0; gh_desc="GitHub 缺"
fi
if [ "$NAS_ADDR_BAD" -eq 1 ]; then
    row "凭据" "NAS 地址层级不对（keys/ 取不到）/ $gh_desc ← 按下面「下一步」修地址"
elif [ "$NAS_CRED_BAD" -eq 1 ]; then
    row "凭据" "NAS 凭据不对（keys/ 401）/ $gh_desc ← 按下面「下一步」重给账号密码"
elif [ "$NAS_RETIRED" -eq 1 ] && [ "$GH_OK" -eq 1 ]; then
    row "凭据" "$nas_desc / $gh_desc —— 本地模式，推 GitHub 够用"
elif [ "$NAS_OK" -eq 1 ] && [ "$GH_OK" -eq 1 ]; then
    row "凭据" "$nas_desc / $gh_desc —— 能推能取密钥"
else
    row "凭据" "$nas_desc / $gh_desc ← 按下面「下一步」补"
fi

# 2026-11-14：线上版本不再靠手写文档。有 token 或 gh 登录态时查一次 releases/latest，
# 与 build.gradle 不一致就点名；查不到只报未知，不挡其余输出（文档曾连续两版没跟上）。
release_tag=""
if [ "$GH_OK" -eq 1 ]; then
    tok="${GITHUB_TOKEN:-${GH_TOKEN:-}}"
    if [ -z "$tok" ] && [ -f /root/.github_token ]; then
        tok=$(tr -d '\r\n' < /root/.github_token 2>/dev/null || true)
    fi
    if [ -z "$tok" ] && [ -f "$HOME/.github_token" ]; then
        tok=$(tr -d '\r\n' < "$HOME/.github_token" 2>/dev/null || true)
    fi
    if command -v gh >/dev/null 2>&1; then
        release_tag=$(GH_TOKEN="$tok" timeout 8 gh api repos/IosephusChen/weekday-alarm/releases/latest \
            --jq .tag_name 2>/dev/null || true)
    elif [ -n "$tok" ] && command -v curl >/dev/null 2>&1; then
        # 2026-12-02：这台机器没装 gh，token 与 curl 都在——直接打 API，别再报「未知」。
        release_tag=$(timeout 8 curl -fsS \
            -H "Authorization: Bearer $tok" -H 'Accept: application/vnd.github+json' \
            https://api.github.com/repos/IosephusChen/weekday-alarm/releases/latest 2>/dev/null \
            | python3 -c 'import json,sys; print(json.load(sys.stdin).get("tag_name",""))' 2>/dev/null || true)
    fi
fi
# gh 在 401 / 网络异常时可能把错误 JSON 打到 stdout，只认 vX.Y.Z 这种真 tag。
case "$release_tag" in
    v[0-9]*.[0-9]*.[0-9]*) ;;
    *) release_tag="" ;;
esac
if [ -z "$release_tag" ]; then
    row "线上" "未知（无 token 或网络不通）"
elif [ "$release_tag" = "v$name" ]; then
    row "线上" "$release_tag（与本地一致）"
else
    row "线上" "$release_tag ← 与本地 v$name 不一致（Release 没建或没更新）"
fi

# 2026-11-09：密钥不再指望「上次那个沙箱」，统一从 NAS 取。这里只报状态不自动拉——
# 交接快照是只读的，拉密钥要联网、要凭据，那属于「动手」不属于「看」。
# 2026-11-30：按 keystore.properties 里真实的 storeFile 判断（原来写死 ../weekdayalarm-release.jks，
# 而 fetch-keys 现在会把 storeFile 改写成 $HOME/keys 下的绝对路径）。
keys_path=""
if [ -f keystore.properties ]; then
    keys_rel=$(sed -n 's/^storeFile=//p' keystore.properties | tr -d '\r')
    if [ -n "$keys_rel" ]; then
        keys_path=$(cd "$(dirname keystore.properties)" \
            && python3 -c "import os,sys;print(os.path.abspath(sys.argv[1]))" "$keys_rel" 2>/dev/null || true)
    fi
fi
if [ -f keystore.properties ] && [ -n "$keys_path" ] && [ -f "$keys_path" ]; then
    row "签名密钥" "在位（$(stat -c%s "$keys_path" 2>/dev/null || echo '?') 字节）——能本地出包"
elif [ "$NAS_RETIRED" -eq 1 ]; then
    row "签名密钥" "不在 → bash tools/fetch-keys.sh（默认从 ~/keys 取）"
elif [ "$NAS_ADDR_BAD" -eq 1 ]; then
    row "签名密钥" "不在，且 NAS 地址层级不对 → 先按「下一步」修地址，再 fetch-keys.sh"
elif [ "$NAS_CRED_BAD" -eq 1 ]; then
    row "签名密钥" "不在，且 NAS 凭据不对 → 先按「下一步」重给账号密码，再 fetch-keys.sh"
elif [ "$NAS_OK" -eq 1 ]; then
    row "签名密钥" "不在，但有 NAS 凭据 → tools/fetch-keys.sh"
else
    row "签名密钥" "不在，也没有 NAS 凭据 → 出包前先向用户要账号"
fi

# 远端：git push 走 github.com 会间歇卡死，这里改走 gh-proxy；25 秒取不到就认输
# behind/ahead 在下面几个分支里赋值，末尾的「下一步」要用，所以先给默认值；
# remote_known 标记「这个差距是不是真数出来的」——取不到时别拿 0 当「已同步」。
behind=0; ahead=0; remote_known=1
REMOTE="https://gh-proxy.com/https://github.com/IosephusChen/weekday-alarm.git"
if timeout 12 git fetch --quiet "$REMOTE" main 2>/dev/null; then
    counts=$(git rev-list --left-right --count FETCH_HEAD...HEAD 2>/dev/null || echo "")
    if [ -n "$counts" ]; then
        behind=$(echo "$counts" | awk '{print $1}')
        ahead=$(echo "$counts" | awk '{print $2}')
        if [ "$behind" -eq 0 ]; then
            row "远端" "领先 $ahead，落后 0（已是最新）"
        else
            row "远端" "领先 $ahead，落后 $behind ← 先 pull --rebase"
        fi
    else
        remote_known=0
        row "远端" "取到了但算不出差距（仓库状态异常）"
    fi
else
    remote_known=0
    local_counts=$(git rev-list --left-right --count origin/main...HEAD 2>/dev/null || echo "")
    if [ -n "$local_counts" ]; then
        row "远端" "12 秒内取不到（抖动），本地 origin/main 记的是：领先 $(echo "$local_counts" | awk '{print $2}')、落后 $(echo "$local_counts" | awk '{print $1}')——可能过期，别当准数"
    else
        row "远端" "12 秒内取不到（抖动），本地也没有 origin/main 可参照"
    fi
fi

stats=$(python3 tools/check_version.py --stats 2>/dev/null) || stats=""
if [ -n "$stats" ]; then row "清单" "${stats#清单 }"; else row "清单" "统计失败，跑 python3 tools/check_version.py 看原因"; fi

# 2026-11-10：内置节假日够不够覆盖明年。平时永远是「ok」，只在 12 月起缺数据时变红——
# 只放在它自己那一行，不和版本 / 清单混，免得平时也要读一遍。
holiday=$(python3 tools/check_holiday_horizon.py 2>/dev/null | head -1)
row "节假日" "$(echo "$holiday" | sed -e 's/^ *ok *//' -e 's/^ *WARN *//' -e 's/^ *FAIL *//')"

echo
echo "-- PLAN.md 交接条 --"
awk '/^## 交接条/{f=1;next} f&&/^## /{exit} f&&NF' PLAN.md

echo
# 2026-11-15：三处 XML 汇总收敛到 tools/test_summary.py；本脚本用 --handoff 模式，
# 它输出两行——第一行人读，第二行是 NEED/OK 机器标记（下面「下一步」要用）。
res=$(python3 tools/test_summary.py --handoff)
res_msg=$(sed -n '1p' <<<"$res")
res_flag=$(sed -n '2p' <<<"$res")
[ -n "$res_flag" ] || res_flag="OK"
row "上次测试" "$res_msg"

# 2026-11-09：从「报状态」再往前一步，给「下一步做什么」。
# 原来六行状态全对，但新会话读完还得自己排序——先取凭据还是先 fetch-keys？落后了要不要先 pull？
# 把排序写进脚本：阻塞项（凭据 / 落后 / 密钥 / 测试基线）排在前面，脏工作区放最后当提醒。
STEPS=()
if [ -n "$snapshot" ]; then
    STEPS+=("确认分支：git checkout main —— $snapshot")
fi
if [ "$NAS_ADDR_BAD" -eq 1 ]; then
    STEPS+=("修 NAS 地址：bash tools/set-access.sh --base=<…/<SHARE>/weekday-alarm>（要给到含 keys/ 的那一级；中文/空格按字节 %20 等编码）")
fi
if [ "$NAS_CRED_BAD" -eq 1 ]; then
    STEPS+=("重给 NAS 凭据：bash tools/set-access.sh --user=U --pass=P（keys/ 回 401，账号或密码不对）")
fi
if [ "$NAS_OK" -eq 0 ] && [ "$NAS_RETIRED" -eq 0 ]; then
    STEPS+=("取 NAS 凭据：bash tools/set-access.sh --base=<…/weekday-alarm> --user=U --pass=P（base 要带 %20 等编码）")
fi
if [ "$GH_OK" -eq 0 ]; then
    if [ "$NAS_RETIRED" -eq 1 ]; then
        STEPS+=("放 GitHub token：cp ~/keys/github-token.txt \$HOME/.github_token && chmod 600")
    else
        STEPS+=("取 GitHub token：bash tools/nas.sh get keys/github-token.txt /root/.github_token")
    fi
fi
if [ "$remote_known" -eq 1 ] && [ "$behind" -gt 0 ]; then
    STEPS+=("落后远端 $behind 个提交 —— git pull --rebase，再动版本号")
fi
# 2026-11-15：地址层级不对 / 凭据不对时，「取签名密钥」不能和「修地址」「重给凭据」
# 并列排在下一步里 —— 同一份输出的「签名密钥」行刚说「先修好再 fetch-keys」，
# 并列会自相矛盾，把下一个会话骗去 fetch-keys 才失败（这正是本次探测要防的事）。
if [ "$NAS_RETIRED" -eq 1 ] \
    && { [ ! -f keystore.properties ] || [ -z "$keys_path" ] || [ ! -f "$keys_path" ]; }; then
    STEPS+=("取签名密钥：bash tools/fetch-keys.sh（默认从 ~/keys 取，要出包才需要）")
elif [ "$NAS_OK" -eq 1 ] && [ "$NAS_ADDR_BAD" -eq 0 ] && [ "$NAS_CRED_BAD" -eq 0 ] \
    && { [ ! -f keystore.properties ] || [ -z "$keys_path" ] || [ ! -f "$keys_path" ]; }; then
    STEPS+=("取签名密钥：bash tools/fetch-keys.sh（要出包才需要）")
fi
if [ "$res_flag" = "NEED" ]; then
    STEPS+=("单测基线不可用 —— bash tools/setup-env.sh（跑完全量再开工）")
fi
if [ "$dirty" -gt 0 ]; then
    STEPS+=("工作区有 $dirty 个未提交改动 —— 先 git diff，别带进下一个提交")
fi

echo
if [ "${#STEPS[@]}" -eq 0 ]; then
    # 2026-11-10：原来写死「10 条待裁决（要图 4 / 要拍板 6）」，清单早变成 5 条全已拍板，
    # 数字抄进脚本就会过期。改成指回交接条那一行，只留「要图的先问」这条不会变的原则。
    row "下一步" "没有阻塞项 —— 照交接条「下一步」那行做；清单里要图的条目先问用户，别凭代码猜美丑"
else
    first=1
    for s in "${STEPS[@]}"; do
        if [ "$first" -eq 1 ]; then row "下一步" "$s"; first=0; else printf '  %-10s %s\n' "" "$s"; fi
    done
fi

# 2026-11-08：状态之外还要指路。原来漏了这句，新会话只看到「在哪」，不知道「该读什么」——
# 而规则全在 AGENTS.md 里，不看就会把踩过的坑再踩一遍（判据只留一份、先方案后动手、
# 美丑不许凭代码猜）。写进脚本，就不靠用户的第一句话记不记得带上这一段。
row "接着读" "AGENTS.md 第一/三/七节 + docs/项目状态.md 第 1/6 节；其余文档按任务查，不要通读"
