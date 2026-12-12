#!/usr/bin/env bash
set -euo pipefail

# Apply only user-facing application labels to the pinned upstream checkout.
python3 - <<'PY'
from pathlib import Path
import re

p = Path("TMessagesProj/src/main/res/values/strings.xml")
s = p.read_text(encoding="utf-8")
for key, value in (("AppName", "NeroGram"), ("AppNameBeta", "NeroGram Beta")):
    pattern = rf'(<string\\s+name="{key}">).*?(</string>)'
    s, count = re.subn(pattern, rf'\\g<1>{value}\\g<2>', s, count=1)
    if count != 1:
        raise SystemExit(f"Expected exactly one {key} string resource; found {count}")
p.write_text(s, encoding="utf-8")
print("NeroGram launcher/app labels applied.")
PY
