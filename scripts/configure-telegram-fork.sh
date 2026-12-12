#!/usr/bin/env bash
set -euo pipefail

: "${NEROGRAM_API_ID:?Set the NEROGRAM_API_ID GitHub Actions secret}"
: "${NEROGRAM_API_HASH:?Set the NEROGRAM_API_HASH GitHub Actions secret}"

if ! [[ "$NEROGRAM_API_ID" =~ ^[0-9]+$ ]]; then
  echo "NEROGRAM_API_ID must contain digits only" >&2
  exit 1
fi
if ! [[ "$NEROGRAM_API_HASH" =~ ^[a-fA-F0-9]{32}$ ]]; then
  echo "NEROGRAM_API_HASH must be exactly 32 hexadecimal characters" >&2
  exit 1
fi

python3 - <<'PY'
import os
from pathlib import Path

build_vars = Path("TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java")
source = build_vars.read_text()
source, id_count = __import__("re").subn(
    r"public static int APP_ID = [0-9]+;",
    f"public static int APP_ID = {os.environ['NEROGRAM_API_ID']};",
    source,
)
source, hash_count = __import__("re").subn(
    r'public static String APP_HASH = "[a-fA-F0-9]+";',
    f'public static String APP_HASH = "{os.environ["NEROGRAM_API_HASH"]}";',
    source,
)
if id_count != 1 or hash_count != 1:
    raise SystemExit("Could not safely patch exactly one Telegram API ID/hash declaration")
build_vars.write_text(source)

props = Path("gradle.properties")
lines = props.read_text().splitlines()
updates = {"APP_PACKAGE": "app.nerogram.client", "APP_VERSION_NAME": "1.0.0"}
for key, value in updates.items():
    prefix = key + "="
    lines = [line for line in lines if not line.startswith(prefix)]
    lines.append(prefix + value)
props.write_text("\n".join(lines) + "\n")
print("Configured NeroGram application ID and version using supplied Telegram API credentials.")
PY
