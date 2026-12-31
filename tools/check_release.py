#!/usr/bin/env python3
"""发版第 7 步核对：latest / version.json / 匿名下载 MD5（2026-12-31 从 tools/ship.sh 抽出）。

为什么单独成文件：这段原来内嵌在 ship.sh 的 heredoc 里。ship 被工具超时截断、或第 7 步
没跑完时，只能整条重来或手工复制脚本；抽出来后可以直接 `./wda verify` 重跑（./wda 会
加载 GITHUB_TOKEN），ship.sh 第 7 步也调用同一份实现，不另写第二份。

用法：
  python3 tools/check_release.py [APK 路径] [--purge-cdn]
  ./wda verify [--purge-cdn]     先 post-push 核 SHA / CI，再跑本脚本

核对项：
  1. releases/latest 指向 v<versionName>
  2. GitHub main 上的 version.json 与 build.gradle 同版
  3. Release 资产里的 APK 匿名下载（不带 Authorization）与本地包 MD5 一致
  --purge-cdn：清 jsDelivr 的 @main 缓存，并确认 CDN 返回的 version.json 与 GitHub 一致
              （发布后只改了同版本文案时必须做，见 docs/流程规范.md 发版节）

退出码：0 全部通过；1 有核对项不通过；2 缺 token / 本地包不存在 / 网络失败，无法核对。
"""
import hashlib
import json
import os
import pathlib
import re
import sys
import time

import requests

ROOT = pathlib.Path(__file__).resolve().parent.parent
REPO = "IosephusChen/weekday-alarm"
CDN_URL = "https://cdn.jsdelivr.net/gh/%s@main/version.json" % REPO
PURGE_URL = "https://purge.jsdelivr.net/gh/%s@main/version.json" % REPO


def gradle_version():
    s = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    name = re.search(r'versionName\s+"([^"]+)"', s).group(1)
    code = int(re.search(r"versionCode\s+(\d+)", s).group(1))
    return name, code


def read_token():
    """环境变量优先（./wda 会加载）；单独跑时兜底读约定凭据文件。"""
    t = os.environ.get("GITHUB_TOKEN", "").strip()
    if t:
        return t
    for p in (pathlib.Path.home() / ".github_token", pathlib.Path("/root/.github_token")):
        if p.is_file():
            try:
                return p.read_text(encoding="utf-8").strip()
            except OSError:
                pass
    return ""


def purge_cdn(v, bad):
    print("-- purge jsDelivr --")
    r = requests.get(PURGE_URL, timeout=60)
    print("  purge         HTTP %d" % r.status_code)
    if r.status_code != 200:
        return bad + 1
    try:
        print("  status        %s" % r.json().get("status", "?"))
    except ValueError:
        pass
    fresh = False
    for _ in range(6):
        c = requests.get(CDN_URL, timeout=60)
        try:
            fresh = c.status_code == 200 and c.json() == v
        except ValueError:
            fresh = False
        if fresh:
            break
        time.sleep(5)
    if fresh:
        print("  CDN           version.json 与 GitHub 一致")
        return bad
    print("  CDN           仍与 GitHub 不一致（CDN 可能还没刷新，稍后再跑一次）")
    return bad + 1


def main():
    args = [a for a in sys.argv[1:] if a != "--purge-cdn"]
    purge = "--purge-cdn" in sys.argv[1:]
    name, code = gradle_version()
    apk = pathlib.Path(args[0]) if args else ROOT / "apk" / ("打工人闹钟-v%s.apk" % name)
    token = read_token()
    if not token:
        print("✗ 没有 GitHub token：$HOME/.github_token 放一份，或经 ./wda verify 运行",
              file=sys.stderr)
        return 2
    if not apk.is_file():
        print("✗ 本地包不存在：%s（第 1 步出包没留下包？）" % apk, file=sys.stderr)
        return 2

    base = "https://api.github.com/repos/" + REPO
    s = requests.Session()
    s.headers.update({"Authorization": "Bearer " + token,
                      "Accept": "application/vnd.github+json"})
    bad = 0
    try:
        r = s.get(base + "/releases/latest", timeout=60)
        r.raise_for_status()
        tag = r.json()["tag_name"]
        print("  latest        %s" % tag)
        bad += tag != "v" + name

        r = s.get(base + "/contents/version.json", params={"ref": "main"}, timeout=60,
                  headers={"Accept": "application/vnd.github.raw"})
        r.raise_for_status()
        v = json.loads(r.text)
        print("  version.json  %s / %d" % (v["versionName"], v["versionCode"]))
        bad += (v["versionName"], v["versionCode"]) != (name, code)

        rel = s.get(base + "/releases/tags/v" + name, timeout=60)
        rel.raise_for_status()
        asset = next((a for a in rel.json().get("assets", [])
                      if a["name"] == "weekday-alarm-%s.apk" % name), None)
        if asset is None:
            print("  APK 资产      找不到")
            bad += 1
        else:
            # 匿名下载：不带 Authorization，模拟用户点 Release 链接拿到的字节。
            # 走 browser_download_url（github.com），不走 API 资产地址——后者在共享 IP 上
            # 会被匿名限流成 403，body 才 279 字节，MD5 必然对不上（2026-11-12 实测）。
            url = asset.get("browser_download_url") or asset["url"]
            hdrs = {} if asset.get("browser_download_url") else {"Accept": "application/octet-stream"}
            anon = requests.get(url, timeout=300, allow_redirects=True, headers=hdrs)
            local = hashlib.md5(apk.read_bytes()).hexdigest()
            remote = hashlib.md5(anon.content).hexdigest()
            print("  匿名下载      HTTP %d，%d 字节" % (anon.status_code, len(anon.content)))
            print("  MD5           %s（本地 %s）" % (remote, local))
            bad += (anon.status_code != 200 or remote != local)

        if purge:
            bad = purge_cdn(v, bad)
    except requests.RequestException as e:
        print("✗ 核对请求失败：%s" % e, file=sys.stderr)
        return 2

    print("  核对结果      %s" % ("通过" if bad == 0 else "不通过（%d 项）" % bad))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
