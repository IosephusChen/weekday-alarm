#!/usr/bin/env python3
"""发版闸门：PLAN.md 顶部必须是本次 versionCode 的明确批准（2026-12-23）。

为什么单独成文件：旧闸门用「状态里含已批准」+「目标版本有数字才算」，两处都太宽：
  - `**已批准**（上一轮：README 重写，已完成）` 也能过；
  - 目标版本写「未定」时直接「视为不占版本」放行。
结果一份已经完成、未指定版本的文档方案，会被 `tools/release.sh` 当成发版许可。

现行口径（与 AGENTS.md 第二节一致）：
  - 只有顶部当前方案块（第一个 ## 之前）的 `> 状态：**已批准**` 才算数；
  - `> 目标版本：` 必须只含一个数字且等于 build.gradle 的 versionCode；
  - 不占版本的改动完成后写 `**已完成**`；出包后 release.sh 会把状态改为已作废。

用法：
  python3 tools/check_release_plan.py            # 在仓库根跑（release.sh 调用）
  python3 tools/check_release_plan.py --self-test # 跑边界用例
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PLAN = ROOT / "PLAN.md"
BUILD = ROOT / "app/build.gradle"


def current_head(text):
    """只取顶部当前方案块：第一个二级标题之前。历史/交接条里的旧状态不算。"""
    head = []
    for line in text.splitlines():
        if line.startswith("## "):
            break
        head.append(line)
    return head


def judge(text, code):
    """返回 (是否通过, 给人看的一句话)。"""
    head = current_head(text)
    if not any(line == "> 状态：**已批准**" for line in head):
        return False, "PLAN.md 顶部当前方案不是本次发版的「**已批准**」"
    targets = [line for line in head if line.startswith("> 目标版本：")]
    if len(targets) != 1:
        return False, "PLAN.md 顶部应当恰好有一行「> 目标版本：」，实际 %d 行" % len(targets)
    numbers = re.findall(r"\d+", targets[0])
    if len(numbers) != 1:
        return False, "目标版本必须恰好写一个数字 versionCode，实际：%s" % targets[0]
    if int(numbers[0]) != code:
        return False, "目标版本 %s ≠ build.gradle 的 %d（版本变了等于旧批准作废）" % (numbers[0], code)
    return True, "方案已批准（目标版本 %d 与 build.gradle 一致）" % code


def read_code():
    m = re.search(r"versionCode\s+(\d+)", BUILD.read_text(encoding="utf-8"))
    if not m:
        raise SystemExit("app/build.gradle 里读不到 versionCode")
    return int(m.group(1))


def self_test():
    cases = [
        ("正常批准", "> 状态：**已批准**\n> 目标版本：346（patch 版）\n", 346, True),
        ("已完成不算", "> 状态：**已完成**\n> 目标版本：346\n", 346, False),
        ("带后缀已批准不算", "> 状态：**已批准**（上一轮：README 重写）\n> 目标版本：346\n", 346, False),
        ("目标版本未定不算", "> 状态：**已批准**\n> 目标版本：未定（只改 README）\n", 346, False),
        ("目标版本不一致", "> 状态：**已批准**\n> 目标版本：345\n", 346, False),
        ("一个数字以上不算", "> 状态：**已批准**\n> 目标版本：346 / v1.27.18\n", 346, False),
        ("只在历史块里的批准不算", "> 状态：**已完成**\n> 目标版本：346\n## 交接条\n> 状态：**已批准**\n> 目标版本：346\n", 346, False),
        ("状态在 ## 之前但目标缺失", "> 状态：**已批准**\n", 346, False),
    ]
    bad = []
    for name, text, code, want in cases:
        got, _ = judge(text, code)
        if got != want:
            bad.append("%s: want %s got %s" % (name, want, got))
    if bad:
        print("FAIL " + "; ".join(bad))
        return 1
    print("ok 发版闸门自测 %d 例通过" % len(cases))
    return 0


def main(argv):
    if "--self-test" in argv:
        return self_test()
    if not PLAN.is_file():
        print("  FAIL 仓库根没有 PLAN.md —— 发版要用户对本次版本明确批准")
        return 1
    code = int(argv[1]) if len(argv) > 1 and argv[1].isdigit() else read_code()
    ok, message = judge(PLAN.read_text(encoding="utf-8"), code)
    if ok:
        print("  ok   " + message)
        return 0
    print("  FAIL " + message)
    print("       发版要用户对本次版本明确批准：只写 `> 状态：**已批准**` 和 `> 目标版本：%d`；不占版本的改动完成后写 `**已完成**`。" % code)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
