#!/bin/sh
set -eu

script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
repo_root=$(CDPATH= cd -- "$script_dir/../../.." && pwd)
helper="$repo_root/.github/scripts/prepare-firebase-android-config.sh"
tmp_dir=$(mktemp -d)
trap 'rm -rf "$tmp_dir"' EXIT HUP INT TERM

cd "$repo_root"
unset GITHUB_OUTPUT 2>/dev/null || true
application_id=$(python3 - <<'PY'
import re
from pathlib import Path

text = Path("app/build.gradle.kts").read_text(encoding="utf-8")
matches = re.findall(
    r'^\s*applicationId\s*=\s*"([^"]+)"', text, flags=re.MULTILINE
)
if len(matches) != 1:
    raise SystemExit(f"Expected one applicationId, found {len(matches)}.")
print(matches[0])
PY
)

python3 - "$tmp_dir" "$application_id" <<'PY'
import json
import sys
from pathlib import Path

root = Path(sys.argv[1])
package = sys.argv[2]
valid = {
    "project_info": {"project_id": "forprompt-ci-test"},
    "client": [{
        "client_info": {
            "mobilesdk_app_id": "1:123456789:android:abcdef",
            "android_client_info": {"package_name": package},
        },
        "api_key": [{"current_key": "test-api-key"}],
        "oauth_client": [{
            "client_type": 3,
            "client_id": "test-web-client.apps.googleusercontent.com",
        }],
    }],
}
(root / "valid.json").write_text(json.dumps(valid), encoding="utf-8")
wrong_package = json.loads(json.dumps(valid))
wrong_package["client"][0]["client_info"]["android_client_info"]["package_name"] = "com.example.wrong"
(root / "wrong-package.json").write_text(json.dumps(wrong_package), encoding="utf-8")
missing_oauth = json.loads(json.dumps(valid))
missing_oauth["client"][0]["oauth_client"] = []
(root / "missing-oauth.json").write_text(json.dumps(missing_oauth), encoding="utf-8")
(root / "invalid.json").write_text("{invalid json", encoding="utf-8")
PY

# Valid repository-provided config.
FORPROMPT_GOOGLE_SERVICES_CONFIG="$tmp_dir/valid.json" sh "$helper"

# Valid Base64 secret is materialized and validated at a caller-selected path.
encoded_config=$(base64 -w 0 "$tmp_dir/valid.json")
FIREBASE_GOOGLE_SERVICES_JSON_BASE64="$encoded_config" \
  FORPROMPT_GOOGLE_SERVICES_CONFIG="$tmp_dir/materialized/google-services.json" \
  sh "$helper"
[ -f "$tmp_dir/materialized/google-services.json" ]
[ "$(stat -c '%a' "$tmp_dir/materialized/google-services.json")" = "600" ]

# Forked pull requests receive a synthetic config for compilation only.
# Capture output so the expected ::warning:: workflow command does not pollute real CI annotations.
FORPROMPT_ALLOW_FIREBASE_STUB=true \
  FORPROMPT_GOOGLE_SERVICES_CONFIG="$tmp_dir/compile-only/google-services.json" \
  sh "$helper" >"$tmp_dir/stub.log" 2>&1
grep -Fq "::warning::" "$tmp_dir/stub.log"
grep -Fq "Firebase Android config source: compile-only-placeholder." "$tmp_dir/stub.log"
python3 - "$tmp_dir/compile-only/google-services.json" "$application_id" <<'PY'
import json
import sys
from pathlib import Path

config = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
assert config["project_info"]["project_id"] == "forprompt-ci-compile-only"
assert config["client"][0]["client_info"]["android_client_info"]["package_name"] == sys.argv[2]
assert config["client"][0]["api_key"][0]["current_key"] == "CI_COMPILE_ONLY_NOT_A_REAL_API_KEY"
PY

expect_failure() {
  label=$1
  shift
  if "$@" >"$tmp_dir/expected-failure.log" 2>&1; then
    echo "Expected Firebase config validation to reject: $label" >&2
    exit 1
  fi
}

expect_failure "missing file" env \
  FORPROMPT_GOOGLE_SERVICES_CONFIG="$tmp_dir/missing.json" sh "$helper"
expect_failure "invalid JSON" env \
  FORPROMPT_GOOGLE_SERVICES_CONFIG="$tmp_dir/invalid.json" sh "$helper"
expect_failure "wrong package" env \
  FORPROMPT_GOOGLE_SERVICES_CONFIG="$tmp_dir/wrong-package.json" sh "$helper"
expect_failure "missing web OAuth client" env \
  FORPROMPT_GOOGLE_SERVICES_CONFIG="$tmp_dir/missing-oauth.json" sh "$helper"
expect_failure "invalid Base64" env \
  FIREBASE_GOOGLE_SERVICES_JSON_BASE64="not valid base64!" \
  FORPROMPT_GOOGLE_SERVICES_CONFIG="$tmp_dir/invalid-base64.json" sh "$helper"

echo "PASS: Firebase config helper validates valid JSON/Base64 and rejects missing, malformed, mismatched, and incomplete configs."
