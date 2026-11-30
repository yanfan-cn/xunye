#!/usr/bin/env python3
"""SPEC-274 i18n gate: fail when user-visible Kotlin/XML still contains hardcoded Chinese.

Usage:
  python tools/i18n_scan.py                      # scan all app sources
  python tools/i18n_scan.py --paths ui/browser   # scan a sub-path (batch scope)
  python tools/i18n_scan.py --json               # machine-readable output

Allowlist: tools/i18n-allowlist.txt
  file:<glob>    skip a file (relative to app/src/main)
  re:<regex>     skip a literal matching the regex
"""
from __future__ import annotations

import argparse
import fnmatch
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAIN = os.path.join(ROOT, 'upstream', 'Xunye', 'app', 'src', 'main')
ALLOWLIST = os.path.join(ROOT, 'tools', 'i18n-allowlist.txt')
CJK = re.compile(r'[\u4e00-\u9fff]')


def load_allowlist():
    files, patterns = [], []
    if not os.path.exists(ALLOWLIST):
        return files, patterns
    for raw in open(ALLOWLIST, encoding='utf-8'):
        line = raw.strip()
        if not line or line.startswith('#'):
            continue
        if line.startswith('file:'):
            files.append(line[5:].strip())
        elif line.startswith('re:'):
            patterns.append(re.compile(line[3:].strip()))
    return files, patterns


def kotlin_strings(path):
    """Yield (line, literal) for Kotlin string/raw-string literals, skipping comments."""
    s = open(path, encoding='utf-8').read()
    out = []
    i = 0
    n = len(s)
    line = 1
    state = 'normal'
    buf = []
    start_line = 0
    while i < n:
        c = s[i]
        if state == 'normal':
            if c == '/' and i + 1 < n and s[i + 1] == '/':
                state = 'line'
                i += 2
                continue
            if c == '/' and i + 1 < n and s[i + 1] == '*':
                state = 'block'
                i += 2
                continue
            if c == '"':
                if s[i:i + 3] == '"""':
                    state = 'raw'
                    buf = []
                    start_line = line
                    i += 3
                    continue
                state = 'str'
                buf = []
                start_line = line
                i += 1
                continue
            if c == '\n':
                line += 1
            i += 1
            continue
        if state == 'line':
            if c == '\n':
                state = 'normal'
                line += 1
            i += 1
            continue
        if state == 'block':
            if c == '*' and i + 1 < n and s[i + 1] == '/':
                state = 'normal'
                i += 2
                continue
            if c == '\n':
                line += 1
            i += 1
            continue
        if state in ('str', 'raw'):
            if state == 'str' and c == '\\':
                buf.append(s[i:i + 2])
                i += 2
                continue
            if state == 'str' and c == '"':
                out.append((start_line, ''.join(buf)))
                state = 'normal'
                i += 1
                continue
            if state == 'raw' and s[i:i + 3] == '"""':
                out.append((start_line, ''.join(buf)))
                state = 'normal'
                i += 3
                continue
            if c == '\n':
                line += 1
            buf.append(c)
            i += 1
            continue
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--paths', nargs='*', default=None,
                    help='sub-paths under app/src/main/java or app/src/main/res')
    ap.add_argument('--json', action='store_true')
    args = ap.parse_args()
    allow_files, allow_res = load_allowlist()

    targets = []
    if args.paths:
        for p in args.paths:
            for base in (os.path.join(MAIN, 'java'), os.path.join(MAIN, 'res')):
                cand = os.path.join(base, p)
                if os.path.exists(cand):
                    targets.append(cand)
    else:
        targets = [os.path.join(MAIN, 'java'), os.path.join(MAIN, 'res')]

    findings = []
    for target in targets:
        if os.path.isfile(target):
            walk = [(os.path.dirname(target), [], [os.path.basename(target)])]
        else:
            walk = os.walk(target)
        for dirpath, _, files in walk:
            for fn in files:
                if not (fn.endswith('.kt') or fn.endswith('.xml')):
                    continue
                path = os.path.join(dirpath, fn)
                rel = os.path.relpath(path, MAIN).replace('\\', '/')
                if any(fnmatch.fnmatch(rel, pat) for pat in allow_files):
                    continue
                if fn.endswith('.kt'):
                    for line, literal in kotlin_strings(path):
                        if not CJK.search(literal):
                            continue
                        if any(p.search(literal) for p in allow_res):
                            continue
                        findings.append({'file': rel, 'line': line, 'text': literal[:200]})
                else:
                    # skip values*/ strings (resources are the destination), scan layouts/drawables
                    if rel.startswith('res/values'):
                        continue
                    text = open(path, encoding='utf-8').read()
                    for m in CJK.finditer(text):
                        line = text.count('\n', 0, m.start()) + 1
                        snippet = m.group(0)
                        if any(p.search(snippet) for p in allow_res):
                            continue
                        findings.append({'file': rel, 'line': line, 'text': snippet})

    if args.json:
        print(json.dumps(findings, ensure_ascii=False, indent=2))
    else:
        for f in findings:
            print(f"{f['file']}:{f['line']}: {f['text']}")
        print(f"\nFINDINGS={len(findings)}", file=sys.stderr)
    sys.exit(1 if findings else 0)


if __name__ == '__main__':
    main()
