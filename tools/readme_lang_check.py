#!/usr/bin/env python3
"""SPEC-322: verify the three README language versions stay in sync.

Checks, for README.md / README.zh-TW.md / README.en.md:
  1. the language switch row exists once, in the fixed order
     简体中文 | 繁體中文 | English, with the current language bold and the
     other two linking to the matching file;
  2. H2/H3 heading sequence, table row count and image order are identical;
  3. every relative link / image path resolves to an existing file;
  4. product terms: English uses "Reader mode" / "Video capsule" and no
     Chinese 净读/净视; Traditional Chinese uses 淨讀 / 淨視 / 巡頁 with no
     common Simplified characters left over;
  5. the English file has no untranslated Chinese sentences outside code
     blocks and the known Chinese document filenames.

Exit code 0 = all checks pass.
"""
from __future__ import annotations

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FILES = {
    "README.md": "简体中文",
    "README.zh-TW.md": "繁體中文",
    "README.en.md": "English",
}
LANG_TO_FILE = {
    "简体中文": "README.md",
    "繁體中文": "README.zh-TW.md",
    "English": "README.en.md",
}

IMAGE_RE = re.compile(r"!\[[^\]]*\]\(([^)]+)\)")
LINK_RE = re.compile(r"(?<!!)\[[^\]]*\]\(([^)]+)\)")
SRC_RE = re.compile(r'src="([^"]+)"')
SWITCH_RE = re.compile(r"^(.*)(简体中文)(.*)(繁體中文)(.*)(English)(.*)$")
CJK_RE = re.compile(r"[\u4e00-\u9fff]{2,}")
SIMPLIFIED = "净读视页签录设图软应这个时内开关长书种为对发进实"

# Chinese text that legitimately stays in the English README: the language
# switch labels and the real (Simplified) document filenames.
ALLOWED_CJK = {"简体中文", "繁體中文", "产品与开发决策基线", "会话状态交接"}

failures: list[str] = []


def check(cond: bool, msg: str) -> None:
    if not cond:
        failures.append(msg)


def read(name: str) -> str:
    return open(os.path.join(ROOT, name), encoding="utf-8").read()


def strip_code(text: str) -> str:
    return re.sub(r"```.*?```", "", text, flags=re.S)


def main() -> int:
    docs = {name: read(name) for name in FILES}

    # 1. switch row
    for name, current in FILES.items():
        lines = docs[name].splitlines()
        hits = [i for i, line in enumerate(lines) if SWITCH_RE.match(line)]
        check(len(hits) == 1, f"{name}: switch row count = {len(hits)} (want 1)")
        if len(hits) != 1:
            continue
        row = lines[hits[0]]
        check(row.strip().count("|") == 2, f"{name}: switch row must have 3 items")
        check(f"<b>{current}</b>" in row, f"{name}: current language not bold")
        for lang, target in LANG_TO_FILE.items():
            if lang == current:
                continue
            check(f'<a href="{target}">{lang}</a>' in row,
                  f"{name}: missing link to {target} labelled {lang}")
        # right under the icon block
        check(lines[hits[0] - 3].strip() == "</p>",
              f"{name}: switch row is not directly under the icon block")

    # 2. structure
    base = docs["README.md"]
    base_heads = [ln for ln in base.splitlines() if re.match(r"#{2,3} ", ln)]
    base_tables = sum(1 for ln in base.splitlines() if ln.startswith("|"))
    base_imgs = IMAGE_RE.findall(base)
    base_bullets = sum(1 for ln in base.splitlines() if ln.startswith("- "))
    for name in ("README.zh-TW.md", "README.en.md"):
        text = docs[name]
        heads = [ln for ln in text.splitlines() if re.match(r"#{2,3} ", ln)]
        check([h.split(" ", 1)[0] for h in heads] == [h.split(" ", 1)[0] for h in base_heads],
              f"{name}: H2/H3 level sequence differs from README.md")
        check(len(heads) == len(base_heads),
              f"{name}: heading count {len(heads)} != {len(base_heads)}")
        check(sum(1 for ln in text.splitlines() if ln.startswith("|")) == base_tables,
              f"{name}: table row count differs from README.md")
        check(sum(1 for ln in text.splitlines() if ln.startswith("- ")) == base_bullets,
              f"{name}: bullet count differs from README.md")
        check(IMAGE_RE.findall(text) == base_imgs,
              f"{name}: image order/paths differ from README.md")

    # 3. links exist
    for name, text in docs.items():
        paths = LINK_RE.findall(text) + SRC_RE.findall(text)
        for p in paths:
            if p.startswith(("http://", "https://", "mailto:", "#")):
                continue
            check(os.path.exists(os.path.join(ROOT, p)), f"{name}: broken path {p}")

    # 4. terms
    en = docs["README.en.md"]
    check("Reader mode" in en, "README.en.md: 'Reader mode' missing")
    check("Video capsule" in en, "README.en.md: 'Video capsule' missing")
    check(not re.search(r"净读|净视|巡页", en), "README.en.md: untranslated 净读/净视/巡页")
    tw = docs["README.zh-TW.md"]
    for term in ("巡頁", "淨讀", "淨視"):
        check(term in tw, f"README.zh-TW.md: missing term {term}")
    tw_body = strip_code(tw).replace("简体中文", "")
    for token in ("产品与开发决策基线", "会话状态交接"):
        tw_body = tw_body.replace(token, "")
    bad = sorted({ch for ch in SIMPLIFIED if ch in tw_body})
    check(not bad,
          "README.zh-TW.md: Simplified characters left over: "
          + " ".join(f"{ch}U+{ord(ch):04X}" for ch in bad))

    # 5. English: no untranslated Chinese sentences
    for line in strip_code(en).splitlines():
        for run in CJK_RE.findall(line):
            if run in ALLOWED_CJK or any(a in run for a in ALLOWED_CJK):
                continue
            failures.append(f"README.en.md: untranslated Chinese text {run!r}")

    if failures:
        print("FAIL")
        for f in failures:
            print(" -", f)
        return 1
    print("PASS: 3 README files in sync (switch row, structure, links, terms)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
