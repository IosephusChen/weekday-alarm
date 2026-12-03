#!/usr/bin/env python3
"""Robolectric 测试类是否都在**每个测试方法**上钉了 @Config（2026-12-03）。

## 为什么要有这个

`docs/恢复说明.md` 里早有一条判据：

    for f in $(grep -rl RobolectricTestRunner app/src/test); do grep -q @Config $f || echo $f; done

它查的是「文件里有没有 @Config」，只要有一处就算通过。于是
`SystemSurfaceNightTest` 里 3 个测试方法、只有 2 个写了 `@Config(sdk = 34)`，
第 3 个 `systemSurfaceFiles_useNightlessTokens` 一直没写而判据永远输出空。

后果不是「少跑一条」，是**整类的测试沙箱都起不来**：没写 @Config 的方法跟随
targetSdk，v1.27.6 升到 37 后 Robolectric 去现拉
`android-all-instrumented:17-robolectric-16653203-i7`（248MB），CI 干净环境拉不到
（`SocketException: Connection reset`），连红三次；本机因为缓存里已有一份，
永远复现不了。**一条永远绿的判据比没有更糟**——这次就是它让问题潜伏了一整个版本。

所以判据换成「逐个方法看」：任何一个 `@Test` / `@Before` / `@After` 方法，
其上方连续的注解块里没有 `@Config`，且类上也没有类级 `@Config`，就算缺。

## 判据

- 类上有 `@Config`（任一种写法）→ 整类通过，方法级不要求（等价语义）。
- 否则：每个 `@Test` / `@Before` / `@After` / `@BeforeClass` / `@AfterClass`
  方法，其正上方的注解块里必须有 `@Config`。
- **不做的事**：不解析 Java 语法，只按行做保守匹配。宁可漏报一条怪写法，
  也不误报正常代码——误报会逼人加 `# noqa`，那等于把这个判据也变成摆设。

## 用法

    python3 tools/check_test_config.py            # 在仓库根跑
    python3 tools/check_test_config.py --self-test
"""

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
TEST_SRC = ROOT / "app/src/test/java"

RUNNER_RE = re.compile(r"\bRobolectricTestRunner\b")
CONFIG_RE = re.compile(r"^\s*@Config\b")
# 需要 @Config 的 JUnit 生命周期注解（Robolectric 按方法起沙箱）
NEEDS_CONFIG_RE = re.compile(r"^\s*@(Test|Before|After|BeforeClass|AfterClass)\b")
CLASS_DECL_RE = re.compile(r"^\s*(public\s+|final\s+|abstract\s+)*class\s+\w+")


def scan(path):
    """返回缺 @Config 的方法名列表（空 = 通过）。"""
    lines = path.read_text(encoding="utf-8").splitlines()

    # 第一遍：有没有类级 @Config —— 出现在 class 声明之前连续的注解块里
    # 从 class 行的**上一行**往上走（不含 class 行本身）
    for i, line in enumerate(lines):
        if CLASS_DECL_RE.match(line):
            for prev in reversed(lines[:i]):
                if CONFIG_RE.match(prev):
                    return []
                if prev.strip().startswith("@") or not prev.strip():
                    continue
                break
            break

    missing = []
    for i, line in enumerate(lines):
        if not NEEDS_CONFIG_RE.match(line):
            continue
        # Java 里 @Config 写在 @Test 之后（同一个注解块），所以要**往下**看：
        # 从当前行起连续收集注解、空行与注释，直到方法签名；在块内找 @Config。
        has_config = False
        name = "?"
        for fwd in lines[i:]:
            s = fwd.strip()
            if CONFIG_RE.match(fwd):
                has_config = True
            if s.startswith("//") or s.startswith("*") or s.startswith("/*"):
                continue
            if s.startswith("@") or not s:
                continue
            m = re.search(r"\b(\w+)\s*\(", s)
            name = m.group(1) if m else "?"
            break
        if not has_config:
            missing.append(name)
    return missing


def collect():
    """返回 [(相对路径, [缺 @Config 的方法…])]，只列有问题的。"""
    bad = []
    for path in sorted(TEST_SRC.rglob("*.java")):
        text = path.read_text(encoding="utf-8")
        if not RUNNER_RE.search(text):
            continue
        gone = scan(path)
        if gone:
            bad.append((path.relative_to(ROOT), gone))
    return bad


def self_test():
    """边界用例：拿临时文件跑，不依赖仓库当前状态。"""
    import tempfile

    good_class_level = """
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class A {
    @Test
    public void one() {}
}
"""
    bad_method = """
@RunWith(RobolectricTestRunner.class)
public class B {
    @Test
    @Config(sdk = 34)
    public void ok() {}

    @Test
    public void noConfig() {}
}
"""
    good_all_methods = """
@RunWith(RobolectricTestRunner.class)
public class C {
    @Test
    @Config(sdk = 34)
    public void a() {}
    @Before
    @Config(sdk = 34)
    public void b() {}
}
"""
    cases = [
        ("类级 @Config 一处足够", good_class_level, []),
        ("方法缺 @Config 要报", bad_method, ["noConfig"]),
        ("每个方法都有", good_all_methods, []),
    ]
    bad = 0
    with tempfile.TemporaryDirectory() as td:
        for title, body, want in cases:
            f = pathlib.Path(td) / "Case.java"
            f.write_text(body, encoding="utf-8")
            got = scan(f)
            flag = "ok  " if got == want else "FAIL"
            if got != want:
                bad += 1
            print("  %s %-24s 得到 %s，期望 %s" % (flag, title, got, want))
    if bad:
        print("\n%d 条边界用例不符预期" % bad)
        return 1
    print("\n边界用例全过（%d 条）" % len(cases))
    return 0


def main():
    if "--self-test" in sys.argv:
        return self_test()

    bad = collect()
    if not bad:
        n = sum(
            1
            for p in TEST_SRC.rglob("*.java")
            if RUNNER_RE.search(p.read_text(encoding="utf-8"))
        )
        print("  ok    %d 个 Robolectric 测试类，每个方法都钉了 @Config" % n)
        return 0

    print("  FAIL  以下测试方法没写 @Config —— 会跟随 targetSdk 去拉新系统构件，")
    print("        本地有缓存看不出来，CI 干净环境直接 SocketException（2026-12-03 已踩）：")
    for path, methods in bad:
        print("    %s" % path)
        for m in methods:
            print("      · %s()" % m)
    print()
    print("  怎么办：给这些方法加 `@Config(sdk = 34)`，或给类加一处类级 @Config。")
    print("  为什么是 34：见 docs/恢复说明.md「四个必踩的坑」第 1 条。")
    return 1


if __name__ == "__main__":
    sys.exit(main())