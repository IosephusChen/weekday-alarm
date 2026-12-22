#!/usr/bin/env python3
"""校验文档里的代码引用（`文件:行号#锚点`）。

2026-11-09：AGENTS 写了两条规矩——引用行号必须当场 grep、给推荐前先验前提。
规矩只靠记性不行，长会话一压缩就滑出视野；用户要求「规则能自动生效」，这个脚本执行
第一条。第二条（推荐依赖的前提）没法机器判，仍靠人。

设计取舍（都踩过）：
- **只扫当前方案节，不扫历史版本节**。历史行号是当时快照，代码一改必然漂，全量扫会
  天天红一片，然后没人再看它——检查一旦没人看，等于不存在。
- **无锚点的引用只 WARN 不 FAIL**。历史引用不可能一次补齐，硬挡会让 CI 长期红。
- **不做模糊匹配**。锚点必须原文包含；否则「行号偏一行」这种正是抓不住的那类漂移。
- **不自动改写文档（默认）**。漂移时只报「锚点现在唯一匹配在第 N 行」，改还是人改。
  2026-11-12 起加 `--fix`：**只有锚点在目标文件里唯一命中时**才改行号，多处命中和
  找不到仍报红——原设计担心的正是这两种，自动改会改错，而文档说错话比没话更糟。
- **只改当前方案节与清单两块被扫区域**。历史版本节的行号是当时快照，不动。

用法：
    python3 tools/check_refs.py            # 校验，FAIL 时 exit 1
    python3 tools/check_refs.py --quiet    # 只报问题
    python3 tools/check_refs.py --fix      # 锚点唯一命中时自动改行号，其余照旧报红
"""

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# 被扫范围（2026-11-09 改：不写死小节名；2026-11-15 二修：终点也不写死版本号）：
# - PLAN：「交接条」之后、到**越界表之前**，即所有**未归档**的方案节。
#   原先把起点写成 `## A5 ·`，A5 一结案改名，脚本就会报「找不到小节起点」把发布挡死；
#   改成按位置切。2026-11-15 归档后，方案节标题从 `## v1.x` 变成
#   `## 当前方案 · 发 v1.x`，而终点仍认 `## v1.` → 一个都匹配不到、end 落到文件末尾，
#   把 `## 越界表` 一起扫了（越界表里写个 `文件:行号` 就莫名变红）。终点改成按「越界表」
#   切，方案节叫什么名字都不影响。
# - 清单：第一个 `### ` 小节起、到下一个 `## ` 之前。同样不认小节名。
PLAN_HEAD = "## 交接条"
PLAN_END_PREFIX = "## 越界表"
LIST_FROM = "### "

CODE_EXT = r"(?:java|kt|xml|py|sh|gradle|json|yml)"
# 锚点排除空白、反引号与常见中文标点，避免把句子尾巴吃进来
REF_RE = re.compile(
    r"([A-Za-z0-9_./-]+\.%s):(\d+)(?:-(\d+))?(?:#([^\s`，。；、）】》」\"']+))?" % CODE_EXT
)
SKIP_DIRS = {".git", "build", ".gradle", ".idea", "node_modules"}

_INDEX = None


def _index_code_files():
    """basename -> [相对路径]，用于解析 `GuideActivity.java` 这类简写。"""
    global _INDEX
    if _INDEX is not None:
        return _INDEX
    idx = {}
    for base, dirs, files in os.walk(ROOT):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for f in files:
            if f.rsplit(".", 1)[-1] in ("java", "kt", "xml", "py", "sh", "gradle", "json", "yml"):
                rel = os.path.relpath(os.path.join(base, f), ROOT)
                idx.setdefault(f, []).append(rel)
    _INDEX = idx
    return idx


def resolve(name):
    """返回 (相对路径, None) 或 (None, 错误原因)。不猜：简写必须唯一命中。"""
    if os.path.exists(os.path.join(ROOT, name)):
        return name, None
    hits = _index_code_files().get(os.path.basename(name), [])
    if len(hits) == 1:
        return hits[0], None
    if not hits:
        return None, "找不到这个文件"
    return None, "简写有歧义，命中 %d 个：%s" % (len(hits), "、".join(sorted(hits)[:3]))


def _squash(s):
    return re.sub(r"\s+", "", s)


def anchor_lines(lines, anchor):
    """锚点在整个文件里逐行匹配，返回命中的行号列表（1 起）。只认单行包含。"""
    a = _squash(anchor)
    return [i + 1 for i, line in enumerate(lines) if a in _squash(line)]


def read_lines(rel):
    with open(os.path.join(ROOT, rel), encoding="utf-8") as f:
        return f.read().splitlines()


def region_plan(lines):
    """交接条之后 → 越界表（或归档前的历史 `## v1.x` 节）之前。交接条本身不扫。

    2026-11-15 二修：归档后方案节标题从 `## v1.x` 变成 `## 当前方案 · 发 v1.x`，
    而终点仍只认 `## v1.` → 一个都匹配不到、end 落到文件末尾，把 `## 越界表`
    一起扫了。终点改成按「越界表」切，同时兼容归档前用历史版本节做分界，取更早者。
    """
    start = 0
    for i, l in enumerate(lines):
        if l.startswith(PLAN_HEAD):
            nxt = next((j for j in range(i + 1, len(lines)) if lines[j].startswith("## ")), None)
            start = nxt if nxt is not None else len(lines)
            break
    end = next((i for i, l in enumerate(lines)
                if i > start and (l.startswith(PLAN_END_PREFIX) or l.startswith("## v1."))),
               len(lines))
    return (start, end) if start < end else None


def region_list(lines):
    """第一个 `### ` 小节 → 下一个 `## ` 之前。新增复核记录会自动纳入，改名也不会失效。"""
    start = next((i for i, l in enumerate(lines) if l.startswith(LIST_FROM)), None)
    if start is None:
        return None
    end = next((i for i, l in enumerate(lines) if i > start and l.startswith("## ")),
               len(lines))
    return start, end


def check_plan_region_leak(lines):
    """守门：扫描区绝不能含「越界表」节。

    归档改名那次（2026-11-15）终点判据失配，end 落到文件末尾，越界表被一起扫：
    越界表里的 `文件:行号` 会被当成当前方案的引用判红。这条自检让「撤掉修复」
    立刻变红，不靠人记。返回 FAIL 条数。

    定位越界表必须用字面量，不能用 PLAN_END_PREFIX：撤修复时改的就是那个常量，
    拿被测逻辑当尺子量被测逻辑，撤掉修复后自检会跟着一起失效（2026-11-15 踩过）。
    """
    overflow = next((i for i, l in enumerate(lines) if l.startswith("## 越界表")), None)
    if overflow is None:
        return 0  # 没有越界表这一节，谈不上泄漏（归档前的旧形态）
    region = region_plan(lines)
    if region is None:
        return 0  # 起点都找不到，check_doc 自己会报 FAIL
    s, e = region
    if e > overflow:
        print("  FAIL  PLAN 扫描区（第 %d–%d 行）盖住了「越界表」（第 %d 行）——"
              "越界表里的 `文件:行号` 会被误判；检查 region_plan 的终点判据。"
              % (s + 1, e, overflow + 1))
        return 1
    return 0


def check_doc(doc, region_fn, label, quiet, fix=False):
    path = os.path.join(ROOT, doc)
    with open(path, encoding="utf-8") as f:
        raw = f.read()
    lines = raw.splitlines()
    r = region_fn(lines)
    if r is None:
        print("  FAIL  %s 里找不到小节起点" % doc)
        return 1
    s, e = r

    total = anchored = fixed = 0
    fails, warns, fix_log = [], [], []
    # 逐行扫而不是拼成一整段：--fix 要知道改的是文档的哪一行。
    # 同一行多处引用时从右往左改，左边匹配的偏移不会被打乱。
    for i in range(s, e):
        line = lines[i]
        for m in reversed(list(REF_RE.finditer(line))):
            name, a, b, anchor = m.group(1), int(m.group(2)), m.group(3), m.group(4)
            total += 1
            rel, err = resolve(name)
            if err:
                fails.append("%s:%d  %s（%s）" % (name, a, name, err))
                continue
            target = read_lines(rel)
            hi = int(b) if b else a
            if a < 1 or hi > len(target):
                fails.append("%s:%s 行号越界（该文件共 %d 行）" % (name, m.group(2), len(target)))
                continue
            if b and a > hi:
                fails.append("%s:%s 区间写倒了" % (name, m.group(2)))
                continue
            if not anchor:
                warns.append("%s%s（无锚点，建议补 `#片段`）"
                             % (name, ":" + m.group(2)))
                continue
            anchored += 1
            now = "\n".join(target[a - 1:hi])
            if _squash(anchor) in _squash(now):
                continue
            # 漂移：给出锚点现在的唯一位置，只建议、不改
            cand = anchor_lines(target, anchor)
            if len(cand) == 1:
                hint = "锚点现在在 %d 行" % cand[0]
            elif cand:
                hint = "锚点在文件里有 %d 处，无法定位" % len(cand)
            else:
                hint = "全文件都找不到这个锚点，可能被改名/删掉了"
            if fix and len(cand) == 1:
                shift = cand[0] - a
                nb = hi + shift if b else None
                if cand[0] >= 1 and (nb is None or 1 <= nb <= len(target)):
                    new_ref = "%s:%d%s%s" % (
                        name, cand[0],
                        ("-%d" % nb) if nb else "",
                        ("#" + anchor) if anchor else "")
                    lines[i] = line[:m.start()] + new_ref + line[m.end():]
                    line = lines[i]
                    fixed += 1
                    fix_log.append("%s:%s → %d" % (name, m.group(2), cand[0]))
                    continue
                hint += "（平移后越界，没有改）"
            fails.append("%s:%d-%d#%s\n        区间现值：「%s」\n        %s"
                         % (name, a, hi, anchor, now.strip()[:80].replace("\n", " "), hint))

    if fix and fixed:
        with open(path, "w", encoding="utf-8") as f:
            f.write("\n".join(lines) + ("\n" if raw.endswith("\n") else ""))
        for entry in fix_log:
            print("  FIX   " + entry)
        print("  已改写 %d 处（仅锚点唯一命中的引用）" % fixed)

    if not quiet:
        print("  %s（第 %d–%d 行）" % (label, s + 1, e))
        print("    引用 %d 处，带锚点 %d 处" % (total, anchored))
        if fix:
            print("    自动改写 %d 处" % fixed)
    for w in warns:
        print("  WARN  " + w)
    for f in fails:
        print("  FAIL  " + f)
    return len(fails)


def main():
    quiet = "--quiet" in sys.argv
    fix = "--fix" in sys.argv
    print("-- 文档引用校验（tools/check_refs.py）--")
    bad = 0
    # 先自检扫描区边界：越界表被一起扫时，下面 check_doc 的报错会指向无辜的历史行，
    # 先看边界止损（2026-11-15 归档改名踩过）。
    bad += check_plan_region_leak(open(os.path.join(ROOT, "PLAN.md"), encoding="utf-8")
                                  .read().splitlines())
    bad += check_doc("PLAN.md", region_plan, "PLAN.md 当前方案节", quiet, fix)
    bad += check_doc("docs/待裁决清单.md", region_list, "清单复核记录与拍板待选", quiet, fix)
    if bad:
        print("\n有 %d 处引用指不准。按 AGENTS.md 的核对规则：行号与锚点当场 grep 确证再写。" % bad)
        return 1
    print("== 通过 ==")
    return 0


if __name__ == "__main__":
    sys.exit(main())
