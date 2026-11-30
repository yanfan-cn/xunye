#!/usr/bin/env python3
"""SPEC-277: generate Traditional Chinese asset documents (zh-rTW / zh-rHK).

Source of truth is `app/src/main/assets/*.md` (Simplified Chinese). Each file is
converted with OpenCC (`s2twp` for Taiwan, `s2hk` for Hong Kong) and then normalized
with the project glossary so product terms keep their official form.

Usage:
  python tools/zh_hant_assets.py            # convert every listed document
  python tools/zh_hant_assets.py --files privacyPolicy.md [...]
"""
from __future__ import annotations

import argparse
import os
import sys

from opencc import OpenCC

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'upstream', 'Xunye', 'app', 'src', 'main', 'assets')
TARGETS = {
    'assets-zh-rTW': OpenCC('s2twp'),
    'assets-zh-rHK': OpenCC('s2hk'),
}
DOCUMENTS = [
    'privacyPolicy.md',
    'onboardingFeatures.md',
    'disclaimer.md',
    'storageHelp.md',
]

# 产品术语/固定译法：转换后统一覆盖，避免转换器改写官方命名。
GLOSSARY = {
    '巡页': '巡頁',
    '净读': '淨讀',
    '净视': '淨視',
    '书源': '書源',
    '书签': '書籤',
}


def convert(text: str, cc: OpenCC) -> str:
    out = cc.convert(text)
    for src, dst in GLOSSARY.items():
        if src in text:
            out = out.replace(cc.convert(src), dst)
    return out


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument('--files', nargs='*', default=None)
    args = ap.parse_args()
    names = args.files or DOCUMENTS
    for name in names:
        source = os.path.join(ASSETS, name)
        if not os.path.exists(source):
            print('missing source: %s' % source, file=sys.stderr)
            return 1
        raw = open(source, encoding='utf-8').read()
        for target, cc in TARGETS.items():
            out_dir = os.path.join(ASSETS, target)
            os.makedirs(out_dir, exist_ok=True)
            with open(os.path.join(out_dir, name), 'w', encoding='utf-8', newline='\n') as fh:
                fh.write(convert(raw, cc))
            print('%-24s -> %s' % (name, target))
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
