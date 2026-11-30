#!/usr/bin/env python3
"""SPEC-274/275: enforce key parity for strings_x_*.xml across four locales.

English (values) / Simplified (values-zh) / Traditional (values-zh-rTW, values-zh-rHK)
must expose exactly the same keys, otherwise a locale silently falls back.

Usage:
  python tools/i18n_keys.py                  # check every strings_x_*.xml
  python tools/i18n_keys.py --files strings_x_browser.xml
"""
from __future__ import annotations

import argparse
import glob
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, 'upstream', 'Xunye', 'app', 'src', 'main', 'res')
LOCALES = ['values', 'values-zh', 'values-zh-rTW', 'values-zh-rHK']
KEY_RE = re.compile(r'<string name="([^"]+)"')


def keys_of(path: str) -> set:
    if not os.path.exists(path):
        return set()
    return set(KEY_RE.findall(open(path, encoding='utf-8').read()))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument('--files', nargs='*', default=None)
    args = ap.parse_args()
    if args.files:
        names = args.files
    else:
        names = sorted({os.path.basename(p)
                        for p in glob.glob(os.path.join(RES, 'values', 'strings_x_*.xml'))})
    failures = 0
    for name in names:
        base = keys_of(os.path.join(RES, 'values', name))
        print('%-38s EN %4d' % (name, len(base)), end='')
        if not base:
            print('  MISSING in values/', file=sys.stderr)
            failures += 1
            continue
        for loc in LOCALES[1:]:
            other = keys_of(os.path.join(RES, loc, name))
            missing = base - other
            extra = other - base
            status = 'OK' if not missing and not extra else 'FAIL'
            print('  %s %d(%s)' % (loc, len(other), status), end='')
            if missing or extra:
                failures += 1
                if missing:
                    print('\n    %s missing %d: %s' % (loc, len(missing), sorted(missing)[:5]), file=sys.stderr)
                if extra:
                    print('\n    %s extra %d: %s' % (loc, len(extra), sorted(extra)[:5]), file=sys.stderr)
        print()
    print('\nFILES_WITH_ISSUES=%d' % failures, file=sys.stderr)
    return 1 if failures else 0


if __name__ == '__main__':
    raise SystemExit(main())
