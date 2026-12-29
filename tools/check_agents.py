#!/usr/bin/env python3
"""AGENTS.md 自检（2026-12-09）。

为什么要有它：AGENTS.md 拆成「公开的项目规则」（仓库里）和「本机全局约定」
（`~/.dsh/AGENTS.md`）之后，维护成本从「同一条规则写几处」变成两个具体风险：

  1. 本机事实漏回公开版——token 路径、某台机器的网络/工具链。对外部读者是噪音，
     换台机器就是错的。要写本机约定，去 `~/.dsh/AGENTS.md`。
  2. 指针指到不存在的文件——死链比没写更糟，新会话会照着找一个不存在的东西
     （2026-12-09 就发现过一次 `~/.dsh/AGENTS-细节.md` 是死链）。

两条都做成会自己红的检查，与 `check_version.py` / `check_refs.py` 同构：
`release.sh`、CI 的 Version consistency job、`tools/wda check` 三处调用。

判据：
  - 公开 `AGENTS.md` ≤ 100 行；出现 `~/`、`/root/`、`$HOME`、`.dsh`、`本机`、`这台机器`
    即失败（这些标记只对这台机器成立）
  - 反引号里的仓库内路径（docs/、tools/、app/、.githooks/、.github/、gradle/ 开头，
    以及 PLAN.md / README.md / version.json / build.gradle / wda）必须存在；
    扫整段反引号，`bash tools/handoff.sh`、`./wda push` 这种命令里的路径也会查
  - 引用规则要用章节标题：`docs/xxx.md` 后面紧跟的「标题」必须命中该文件的某个标题；
    AGENTS.md 里不许写 `§六` / `第六节` 这类数字节号（2026-12-30 起，重排后编号会漂）
  - 本机有 `~/.dsh/AGENTS.md` 时，也查它 ≤ 100 行；CI 上没有这个文件，跳过

用法：`python3 tools/check_agents.py`（仓库根，或任意目录——脚本自己找仓库根）
"""

import os
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
AGENTS = ROOT / "AGENTS.md"
# 默认是 DSH 自己的 ~/.dsh/AGENTS.md。WSL 里 DSH 装在 Windows 上时，
# 实体在 /mnt/c/Users/<你>/.dsh/AGENTS.md——用 WDA_GLOBAL_AGENTS 指过去，
# 否则这条检查在 WSL 侧只会静默跳过。
_GLOBAL_ENV = os.environ.get("WDA_GLOBAL_AGENTS", "").strip()
GLOBAL = pathlib.Path(_GLOBAL_ENV) if _GLOBAL_ENV else pathlib.Path.home() / ".dsh" / "AGENTS.md"

LIMIT = 100
# 只对这台机器成立的标记。公开版里出现任何一条都算漏回。
MARKERS = ["~/", "/root/", "$HOME", ".dsh", "本机", "这台机器"]
PREFIXES = ("docs/", "tools/", "app/", ".githooks/", ".github/", "gradle/")
FILES = ("PLAN.md", "README.md", "version.json", "build.gradle", "wda")

fails = []
oks = []


def fail(msg, detail=""):
    fails.append(msg)
    print("  FAIL " + msg)
    if detail:
        print("       " + detail)


def ok(msg):
    oks.append(msg)
    print("  ok   " + msg)


def check_file(path, label):
    """查行数；文件不存在返回 None。"""
    if not path.exists():
        return None
    text = path.read_text(encoding="utf-8")
    lines = text.splitlines()
    if len(lines) > LIMIT:
        fail(
            "%s 有 %d 行，超过 %d 行上限" % (label, len(lines), LIMIT),
            "把细节搬进 docs/协作细节.md，本文件只留一句规则 + 指针",
        )
    else:
        ok("%s %d 行（上限 %d）" % (label, len(lines), LIMIT))
    return text


def main():
    text = check_file(AGENTS, "AGENTS.md")
    if text is None:
        print("  FAIL 仓库根没有 AGENTS.md")
        return 1

    print("-- 本机事实（只该出现在 ~/.dsh/AGENTS.md）--")
    hits = []
    for n, line in enumerate(text.splitlines(), 1):
        for marker in MARKERS:
            if marker in line:
                hits.append((n, marker, line))
    if hits:
        for n, marker, line in hits:
            fail(
                "AGENTS.md:%d 出现「%s」" % (n, marker),
                line.strip()[:100],
            )
    else:
        ok("没有 token 路径 / 本机网络 / 沙箱字样")

    print("-- 反引号里的仓库内路径 --")
    refs = set()
    for raw in re.findall(r"`([^`]+)`", text):
        # 2026-12-30：扫整段反引号而不是只看首个 token。原来 `bash tools/handoff.sh`
        # 的首个 token 是 bash，被直接跳过；`./wda push` 也一样。
        for part in raw.split():
            token = part.rstrip(".,;:，。；：）)")
            if token.startswith("./"):
                token = token[2:]
            if not (token.startswith(PREFIXES) or token in FILES):
                continue
            if "*" in token or "<" in token or "…" in token or ":" in token:
                continue
            refs.add(token)
    missing = sorted(r for r in refs if not (ROOT / r).exists())
    if missing:
        for r in missing:
            fail("AGENTS.md 指到不存在的路径：%s" % r)
    else:
        ok("%d 个路径都存在" % len(refs))

    print("-- 章节引用（用标题，不写数字节号）--")
    numeric = []
    for n, line in enumerate(text.splitlines(), 1):
        if re.search(r"§\s*[0-9一二三四五六七八九十]+|第[0-9一二三四五六七八九十]+节", line):
            numeric.append((n, line))
    if numeric:
        for n, line in numeric:
            fail("AGENTS.md:%d 用数字节号引用规则，改成章节标题" % n, line.strip()[:100])
    else:
        ok("没有数字节号引用")

    bad_titles = []
    checked = 0
    for n, line in enumerate(text.splitlines(), 1):
        for m in re.finditer(r"`(docs/[^`]+\.md)`\s*(?:的)?\s*「([^」]+)」", line):
            rel, title = m.group(1), m.group(2)
            target = ROOT / rel
            if not target.exists():
                continue  # 路径缺失由上面的路径检查报
            checked += 1
            heads = [h.lstrip("#").strip() for h in
                     target.read_text(encoding="utf-8").splitlines() if h.startswith("#")]
            if not any(title in h for h in heads):
                bad_titles.append((n, rel, title))
    if bad_titles:
        for n, rel, title in bad_titles:
            fail("AGENTS.md:%d 引用的标题不存在：%s「%s」" % (n, rel, title))
    else:
        ok("%d 处文档标题引用都存在" % checked)

    print("-- 本机全局文件 --")
    # 2026-12-09：全局 AGENTS 必须是真文件（Windows 原生 DSH 用不了 Linux 软链）。
    # 软链断了比没有更糟，要红；显式指了 WDA_GLOBAL_AGENTS 却找不到，也要红。
    if _GLOBAL_ENV and not GLOBAL.exists():
        fail("WDA_GLOBAL_AGENTS 指向的文件不存在：%s" % GLOBAL)
    elif GLOBAL.is_symlink() and not GLOBAL.exists():
        fail("~/.dsh/AGENTS.md 是软链，但目标不存在（软链断了）",
             "把实体复制回 ~/.dsh/AGENTS.md，或把 toolchain 一起搬过来再建软链")
    elif GLOBAL.exists():
        check_file(GLOBAL, "~/.dsh/AGENTS.md")
    else:
        print("  -    没有 ~/.dsh/AGENTS.md（跳过；CI 上正常）")

    if fails:
        print("\n== 不通过：%d 处 ==" % len(fails))
        return 1
    print("\n== 通过 ==")
    return 0


if __name__ == "__main__":
    sys.exit(main())