#!/usr/bin/env bash
set -euo pipefail

# Apply only user-facing application labels to the pinned upstream checkout.
python3 - <<'PY'
from pathlib import Path
import re

p = Path("TMessagesProj/src/main/res/values/strings.xml")
if not p.is_file():
    raise SystemExit(f"Missing Android strings resource: {p}")
s = p.read_text(encoding="utf-8")
for key, value in (("AppName", "NeroGram"), ("AppNameBeta", "NeroGram Beta")):
    pattern = rf'(<string\s+name="{key}"[^>]*>).*?(</string>)'
    s, count = re.subn(pattern, lambda m: m.group(1) + value + m.group(2), s, count=1, flags=re.S)
    if count != 1:
        raise SystemExit(f"Expected exactly one {key} string resource; found {count}")
p.write_text(s, encoding="utf-8")
print("NeroGram app labels applied.")
PY
