#!/usr/bin/env python3
"""版本一致性校验（2026-11-06，多端协作基建）。

为什么单独成文件：这套检查原本内联在 tools/release.sh 里，只有"出包的那台机器"
跑得到。多端开发之后，Trae / 网页 agent / CI 都可能改文档和版本号，而它们不会去跑
release.sh——漏改一处，只有到下次出包才炸，或者更糟：CI 全绿、线上两个版本说法打架。

现在 release.sh 与 .github/workflows/android.yml 都调这一个文件。检查项只有一处
实现，本机能过、CI 就能过，反之亦然。

判据分两档：
  FAIL  build.gradle 与六处文档的版本号不一致 —— 直接坏在用户眼前，必须挡
  WARN  version.json 落后 —— 「版本号已升、还没出包」的正常中间态，只提示

用法：
  python3 tools/check_version.py          # 在仓库根跑
  python3 tools/check_version.py --quiet  # 只输出 FAIL/WARN
  python3 tools/check_version.py --version  # 只打「版本名 versionCode」，给 tools/handoff.sh 读
"""

import json
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
QUIET = "--quiet" in sys.argv

fails = []
warns = []


def ok(msg):
    if not QUIET:
        print("  ok   " + msg)


def fail(msg, detail=""):
    fails.append(msg)
    print("  FAIL " + msg)
    if detail:
        print("       " + detail)


def warn(msg, detail=""):
    warns.append(msg)
    print("  WARN " + msg)
    if detail:
        print("       " + detail)


def read(rel):
    p = ROOT / rel
    if not p.exists():
        fail("缺少文件 %s" % rel)
        return ""
    return p.read_text(encoding="utf-8")


def need(rel, needle, what):
    """文件里必须出现 needle 这个字串。"""
    text = read(rel)
    if not text:
        return
    if needle in text:
        ok("%s —— %s" % (what, rel))
    else:
        fail("%s —— %s 里找不到：%s" % (what, rel, needle))


def first_changelog_entry():
    """内置更新日志（res/raw/changelog_*.txt）的第一条：version / date / title / notes。

    2026-12-31：release.sh 从这条生成 version.json。发版后只改更新文案时两处要一起改，
    原来没有任何检查会拦住漏改一处——弹窗（读 version.json）和 App 内更新日志
    （读内置数据）就会各说各话。这里按 release.sh 同一套规则解析首条，供比对。
    """
    files = sorted((ROOT / "app/src/main/res/raw").glob("changelog_*.txt"),
                   key=lambda p: int(p.stem.split("_")[1]))
    entry = None
    for path in files:
        for raw in path.read_text(encoding="utf-8").splitlines():
            line = raw.strip()
            if not line or line.startswith("#"):
                continue
            if line.startswith("- "):
                if entry is not None:
                    entry["notes"].append(line[2:].strip())
                continue
            if entry is not None:
                return entry
            parts = line.split("|", 3)
            if len(parts) != 4:
                return None
            entry = {"code": int(parts[0]), "version": parts[1].strip(),
                     "date": parts[2].strip(), "title": parts[3].strip(), "notes": []}
    return entry


# ---------------------------------------------------------------- 交接条 / 清单
# 为什么由脚本数：交接条里的「39 条 / 已做 14 条…」是手写的，2026-11-08 实测已经
# 漂成「44 条 / 已做 12 条…」——新会话先读的就是这一行，读到的是错数。改成
# 「清单是唯一真相源，交接条只是它的摘要」：两边不一致就红，人不用记。
BUCKETS = ("已做", "部分已做", "不成立", "不改", "待裁决")


def classify(status):
    """把状态列归到五档。归不进去返回 None（宁可红，也不悄悄算漏）。"""
    s = status.replace("**", "").strip()
    if s.startswith("部分已做"):
        return "部分已做"
    if s.startswith("已做"):
        return "已做"
    if "不成立" in s[:20]:
        return "不成立"
    if s.startswith(("不做", "前半不做", "不改")):
        return "不改"
    if s.startswith("待裁决"):
        return "待裁决"
    return None


def checklist_rows():
    """返回 [(编号, 归类)]，只认 # 列是 A1 / B2 / C3 这种的表格行。"""
    text = read("docs/待裁决清单.md")
    out = []
    for line in text.splitlines():
        if not line.startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 3 or not re.fullmatch(r"[ABC]\d+", cells[0]):
            continue
        out.append((cells[0], classify(cells[-1])))
    return out


def checklist_counts():
    rows = checklist_rows()
    counts = {k: 0 for k in BUCKETS}
    unknown = [tag for tag, bucket in rows if bucket is None]
    for _tag, bucket in rows:
        if bucket:
            counts[bucket] += 1
    return rows, counts, unknown


def print_stats():
    rows, counts, unknown = checklist_counts()
    line = ("清单 %d 条：已做 %d / 部分已做 %d / 不成立 %d / 不改 %d / 待裁决 %d"
            % (len(rows), counts["已做"], counts["部分已做"], counts["不成立"],
               counts["不改"], counts["待裁决"]))
    # 拼成一行：handoff.sh 直接把它塞进表格，换行会破坏对齐
    if unknown:
        line += "；无法归类：" + "、".join(unknown)
    print(line)


if "--stats" in sys.argv:
    print_stats()
    sys.exit(0)

# ---------------------------------------------------------------- 版本号来源
gradle = read("app/build.gradle")
if not gradle:
    sys.exit(1)
m_code = re.search(r"versionCode\s+(\d+)", gradle)
m_name = re.search(r'versionName\s+"([^"]+)"', gradle)
if not m_code or not m_name:
    fail("app/build.gradle 里读不到 versionCode / versionName")
    sys.exit(1)
CODE, NAME = int(m_code.group(1)), m_name.group(1)

# 2026-12-12：版本号解析只留这一处。tools/handoff.sh 原来自己 sed 一遍 build.gradle，
# 与这里的正则迟早不同步（两处口径漂移过一次：清单统计）。加个只读输出给它用。
if "--version" in sys.argv:
    print("%s %d" % (NAME, CODE))
    sys.exit(0)

print("== 版本 v%s / %d ==" % (NAME, CODE))

# ---------------------------------------------------------------- 六处文档
print("-- 一处源头 + 六处引用 --")
need("app/build.gradle", "versionCode %d" % CODE, "versionCode 源头")
need("app/src/main/res/raw/changelog_1.txt", "%d|%s|" % (CODE, NAME), "Changelog 首条")
need("docs/更新日志.md", "### v%s（versionCode %d）" % (NAME, CODE), "更新日志首条标题")
need("docs/打工人闹钟-使用说明.md", "当前版本：**v%s**" % NAME, "使用说明版本头")
need("docs/打工人闹钟-使用说明.md", "weekday-alarm-%s.apk" % NAME, "使用说明安装包名")
need("docs/打工人闹钟-使用说明.md", "versionCode %d）" % CODE, "使用说明 versionCode")
need("docs/项目状态.md", "**v%s / versionCode %d**" % (NAME, CODE), "项目状态表")
need("README.md", "**v%s" % NAME, "README 版本号")

# 反向：旧安装包名不能留在使用说明里。v1.0.10 就是头部三行改了、正文还写着旧包名，
# 检查全绿，用户在安装步骤里看到的是上一版的文件名。
usage = read("docs/打工人闹钟-使用说明.md")
stale = sorted(set(re.findall(r"(?:打工人闹钟-v|weekday-alarm-)[\d.]+\.apk", usage)) - {"weekday-alarm-%s.apk" % NAME})
if stale:
    fail("使用说明里还留着旧安装包名", "、".join(stale))
else:
    ok("使用说明无旧安装包名")

# ---------------------------------------------------------------- version.json
# 「检查更新」唯一的数据源。落后于 build.gradle 时只警告：那是「版本号已升、还没跑
# release.sh」的正常中间态，不该把开发分支判红；但一旦发版后还落后，就是 App 里
# 提示下载旧包的现场。
print("-- version.json（检查更新数据源）--")
vj_path = ROOT / "version.json"
if not vj_path.exists():
    warn("version.json 不存在，跑一次 tools/release.sh --check 生成")
else:
    try:
        vj = json.loads(vj_path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as e:
        fail("version.json 不是合法 JSON", str(e))
        vj = None
    if vj:
        v_code, v_name = vj.get("versionCode"), vj.get("versionName")
        if v_code == CODE and v_name == NAME:
            ok("version.json 与 build.gradle 同版（%d / %s）" % (v_code, v_name))
            # 同版时再校验下载链接：链接错了就是「提示有新版本、下载到 404」
            apk = vj.get("apk", "")
            if "weekday-alarm-%s.apk" % NAME in apk and "/v%s/" % NAME in apk:
                ok("version.json 下载链接指向本版")
            else:
                fail("version.json 的 apk 链接不是本版", apk)
            # 2026-12-31：同版时 title / notes / published 必须等于内置日志首条。
            # 两处不一致时，更新弹窗（读 version.json）和 App 内更新日志（读内置数据）
            # 会显示两套说法；发版后单独改文案最容易漏一处，这里当场变红。
            entry = first_changelog_entry()
            if entry is None:
                fail("读不到内置更新日志首条，无法核对 version.json 的 title / notes")
            else:
                want = {"published": entry["date"].replace("/", "-"),
                        "title": entry["title"],
                        "notes": entry["notes"]}
                got = {k: vj.get(k) for k in want}
                if got == want:
                    ok("version.json 的 title / notes / published 与内置日志首条一致")
                else:
                    diff = [k for k in want if got.get(k) != want[k]]
                    fail("version.json 与内置日志首条不一致（%s）" % "、".join(diff),
                         "两处要一起改：app/src/main/res/raw/changelog_1.txt 首条 与 version.json"
                         "（规则见 docs/流程规范.md 发版节）")
        else:
            warn("version.json 仍是 %s / %s，落后于 build.gradle 的 %s / %d"
                 % (v_name, v_code, NAME, CODE),
                 "若本版已发版，说明漏跑 release.sh 或漏提交 version.json")

# ---------------------------------------------------------------- 交接条 vs 清单
# 摘要允许比清单短，但不允许比清单旧。五档数字、总条数，有一个对不上就 FAIL。
print("-- 交接条与清单 --")
rows, counts, unknown = checklist_counts()
if not rows:
    fail("docs/待裁决清单.md 里没解析到任何条目")
if unknown:
    fail("清单状态列有无法归类的条目", "、".join(unknown))
if rows and not unknown:
    ok("清单解析到 %d 条" % len(rows))

plan = read("PLAN.md")
line = next((l for l in plan.splitlines()
             if "条正文在" in l and "待裁决清单" in l), "")
if not line:
    fail("PLAN.md 交接条里找不到「N 条正文在 docs/待裁决清单.md」那一行")
else:
    def num(seg, label):
        m = re.search(label + r"\s*(\d+)\s*条", seg)
        return int(m.group(1)) if m else None

    claimed = {}
    m = re.search(r"(\d+)\s*条正文在", line)
    claimed["总条数"] = int(m.group(1)) if m else None
    # 按顿号切段再认标签：「部分已做」必须先判，否则会被「已做」抢走
    for seg in line.split("、"):
        if "部分已做" in seg:
            claimed["部分已做"] = num(seg, "部分已做")
        elif "已做" in seg:
            claimed["已做"] = num(seg, "已做")
        elif "不成立" in seg:
            claimed["不成立"] = num(seg, "不成立")
        elif "不改" in seg:
            claimed["不改"] = num(seg, "不改")
    m = re.search(r"剩\s*(\d+)\s*条", line)
    claimed["待裁决"] = int(m.group(1)) if m else None

    expect = {"总条数": len(rows)}
    expect.update(counts)
    bad = []
    for k in ("总条数",) + BUCKETS:
        if claimed.get(k) is None:
            bad.append("%s（交接条没写）" % k)
        elif claimed[k] != expect[k]:
            bad.append("%s（交接条 %d / 清单 %d）" % (k, claimed[k], expect[k]))
    if bad:
        fail("交接条摘要与清单不一致", "；".join(bad))
    else:
        ok("交接条与清单一致（%d 条：已做 %d / 部分已做 %d / 不成立 %d / 不改 %d / 待裁决 %d）"
           % (len(rows), counts["已做"], counts["部分已做"], counts["不成立"],
              counts["不改"], counts["待裁决"]))

    # 2026-11-08：只比数字不够。交接条「下一步」点名了 10 个编号，其中 B10 早已
    # 「前半不做、后半拆走」，真正待裁决的 C4 反倒没提——而总数刚好也是 10，
    # 五档数字全对，校验一路绿。结果新会话照着去要 B10 的截图（要不到），
    # C4 永远没人拍板。现在把「交接条点到的编号」和「清单里待裁决的编号」按集合比。
    step = next((l for l in plan.splitlines() if l.startswith("- **下一步**")), "")
    if not step:
        fail("PLAN.md 交接条里找不到「- **下一步**」那一行")
    else:
        pending = {tag for tag, bucket in rows if bucket == "待裁决"}
        # C3 是 A14 的后半，正文合并处理，不是独立条目
        named = set(re.findall(r"\b([ABC]\d+)\b", step)) - {"C3"}
        if named != pending:
            parts = []
            if pending - named:
                parts.append("漏了 " + "、".join(sorted(pending - named)))
            if named - pending:
                parts.append("多写了 " + "、".join(sorted(named - pending))
                             + "（清单里不是待裁决）")
            fail("交接条「下一步」的编号与清单待裁决条目不一致", "；".join(parts))
        else:
            ok("交接条「下一步」点名 %d 条，与清单待裁决逐一对应" % len(pending))

# ---------------------------------------------------------------- 项目状态首行
# 第 3 行是全文档被要求「开工先读」的那句，2026-11-08 实测还停在 v1.22.0 / 292，
# 而正文表格已经是 296。同一份文件两个版本号，错的偏偏是先读的那个。
print("-- 项目状态首行 --")
status_doc = read("docs/项目状态.md")
headline = next((l for l in status_doc.splitlines()
                 if l.startswith("> **一句话现状**")), "")
if not headline:
    fail("docs/项目状态.md 里没有「一句话现状」那一行")
else:
    m = re.search(r"v(\d+\.\d+\.\d+)\s*/\s*(\d+)", headline)
    if not m:
        fail("项目状态首行没写「vX.Y.Z / NNN」", headline[:60])
    elif m.group(1) != NAME or int(m.group(2)) != CODE:
        fail("项目状态首行是 v%s / %s，build.gradle 是 v%s / %d"
             % (m.group(1), m.group(2), NAME, CODE))
    else:
        ok("项目状态首行与 build.gradle 同版（v%s / %d）" % (NAME, CODE))

# ---------------------------------------------------------------- 发版闸门自测
# 2026-12-23：release.sh 的方案闸门抽成 tools/check_release_plan.py 单一实现；
# 自测跟着版本检查跑（CI 的 Version consistency、release.sh、wda check 都会经过）。
print("-- 发版闸门自测 --")
try:
    gate = subprocess.run(
        [sys.executable, str(ROOT / "tools/check_release_plan.py"), "--self-test"],
        capture_output=True, text=True, timeout=30)
except Exception as e:
    fail("check_release_plan.py --self-test 没跑起来", str(e))
else:
    if gate.returncode != 0:
        fail("发版闸门自测失败", (gate.stdout + gate.stderr).strip())
    elif not QUIET:
        print("  " + gate.stdout.strip())

# ---------------------------------------------------------------- 结论
print()
if fails:
    print("== 不通过：%d 处必须修 ==" % len(fails))
    for f in fails:
        print("  - " + f)
    sys.exit(1)
if warns:
    print("== 通过（%d 条提醒，不阻塞）==" % len(warns))
else:
    print("== 全部通过 ==")
sys.exit(0)
