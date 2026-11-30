#!/usr/bin/env python3
"""SPEC-274/275: generate Traditional Chinese (zh-rTW / zh-rHK) string files.

Source of truth is `res/values-zh/strings_x_*.xml` (Simplified). Each value is
converted with OpenCC (`s2twp` for Taiwan, `s2hk` for Hong Kong) and then
normalized with the project glossary so product terms keep their official form.

Usage:
  python tools/zh_hant.py                 # regenerate every strings_x_*.xml
  python tools/zh_hant.py --files strings_x_browser.xml [...]
"""
from __future__ import annotations

import argparse
import glob
import os
import re
import sys

from opencc import OpenCC

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, 'upstream', 'Xunye', 'app', 'src', 'main', 'res')
ZH_DIR = os.path.join(RES, 'values-zh')
TARGETS = {
    'values-zh-rTW': OpenCC('s2twp'),
    'values-zh-rHK': OpenCC('s2hk'),
}

# 产品术语/固定译法：转换后统一覆盖，避免转换器改写官方命名。
GLOSSARY = {
    '巡页': '巡頁',
    '净读': '淨讀',
    '净视': '淨視',
    '书源': '書源',
    '书签': '書籤',
    '追更': '追更',
    '章节': '章節',
}

STRING_RE = re.compile(r'(<string name="[^"]+">)(.*?)(</string>)', re.S)


def convert(text: str, cc: OpenCC) -> str:
    out = cc.convert(text)
    for src, dst in GLOSSARY.items():
        if src in text:
            out = out.replace(cc.convert(src), dst)
    return out


def process(path: str) -> int:
    name = os.path.basename(path)
    raw = open(path, encoding='utf-8').read()
    count = 0

    def repl_for(cc: OpenCC):
        def repl(m: re.Match) -> str:
            nonlocal count
            count += 1
            return m.group(1) + convert(m.group(2), cc) + m.group(3)
        return repl

    for target_dir, cc in TARGETS.items():
        count = 0
        body = STRING_RE.sub(repl_for(cc), raw)
        out_dir = os.path.join(RES, target_dir)
        os.makedirs(out_dir, exist_ok=True)
        out_path = os.path.join(out_dir, name)
        with open(out_path, 'w', encoding='utf-8', newline='\n') as fh:
            fh.write(body)
        print('%-40s -> %-16s %d strings' % (name, target_dir, count))
    return 0


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument('--files', nargs='*', default=None)
    args = ap.parse_args()
    if args.files:
        paths = [os.path.join(ZH_DIR, f) for f in args.files]
    else:
        paths = sorted(glob.glob(os.path.join(ZH_DIR, 'strings_x_*.xml')))
    if not paths:
        print('no source files found under values-zh', file=sys.stderr)
        return 1
    for p in paths:
        if not os.path.exists(p):
            print('missing source: %s' % p, file=sys.stderr)
            return 1
        process(p)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
