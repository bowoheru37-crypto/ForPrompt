#!/bin/sh
set -eu

script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
repo_root=$(CDPATH= cd -- "$script_dir/../../.." && pwd)
helper="$repo_root/.github/scripts/ensure-debug-app-installed.sh"
tmp_dir=$(mktemp -d)
trap 'rm -rf "$tmp_dir"' EXIT HUP INT TERM

mkdir -p "$tmp_dir/bin" "$tmp_dir/apk"
cat > "$tmp_dir/bin/adb" <<'ADB'
#!/bin/sh
set -eu
state_dir="${ADB_TEST_STATE:?ADB_TEST_STATE is required}"
if [ "${1:-}" = "shell" ] && [ "${2:-}" = "pm" ] && [ "${3:-}" = "path" ]; then
  if [ -f "$state_dir/installed" ]; then
    printf 'package:/data/app/mock/base.apk\r\n'
    exit 0
  fi
  exit 1
fi
if [ "${1:-}" = "install" ] && [ "${2:-}" = "-r" ]; then
  printf '%s\n' "${3:-}" >> "$state_dir/install.log"
  if [ "${ADB_TEST_INSTALL_FAIL:-0}" = "1" ]; then
    exit 1
  fi
  touch "$state_dir/installed"
  printf 'Success\n'
  exit 0
fi
echo "Unexpected adb invocation: $*" >&2
exit 2
ADB
chmod +x "$tmp_dir/bin/adb"
printf 'fake debug apk\n' > "$tmp_dir/apk/app-debug.apk"

# Existing package: do not reinstall.
mkdir -p "$tmp_dir/already-installed"
touch "$tmp_dir/already-installed/installed"
PATH="$tmp_dir/bin:$PATH" \
  ADB_TEST_STATE="$tmp_dir/already-installed" \
  FORPROMPT_APP_ID="com.aistudio.forgestudio.kvrpzx" \
  FORPROMPT_DEBUG_APK="$tmp_dir/apk/app-debug.apk" \
  sh "$helper"
[ ! -f "$tmp_dir/already-installed/install.log" ]

# Missing package: install once, then verify package path.
mkdir -p "$tmp_dir/missing"
PATH="$tmp_dir/bin:$PATH" \
  ADB_TEST_STATE="$tmp_dir/missing" \
  FORPROMPT_APP_ID="com.aistudio.forgestudio.kvrpzx" \
  FORPROMPT_DEBUG_APK="$tmp_dir/apk/app-debug.apk" \
  sh "$helper"
[ -f "$tmp_dir/missing/installed" ]
[ "$(wc -l < "$tmp_dir/missing/install.log" | tr -d ' ')" = "1" ]

# Failed install: propagate failure and never report a false success.
mkdir -p "$tmp_dir/install-fails"
if PATH="$tmp_dir/bin:$PATH" \
  ADB_TEST_STATE="$tmp_dir/install-fails" \
  ADB_TEST_INSTALL_FAIL=1 \
  FORPROMPT_APP_ID="com.aistudio.forgestudio.kvrpzx" \
  FORPROMPT_DEBUG_APK="$tmp_dir/apk/app-debug.apk" \
  sh "$helper" >"$tmp_dir/install-fail.log" 2>&1; then
  echo "Expected the guarded install to fail when adb install fails." >&2
  exit 1
fi

echo "PASS: existing package, guarded install, and install-failure paths."
