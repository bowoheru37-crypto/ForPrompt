#!/bin/sh
set -eu

config_path="${FORPROMPT_GOOGLE_SERVICES_CONFIG:-app/google-services.json}"
config_dir=$(dirname "$config_path")
secret_payload="${FIREBASE_GOOGLE_SERVICES_JSON_BASE64:-}"

if [ -n "$secret_payload" ]; then
  mkdir -p "$config_dir"
  tmp_config=$(mktemp "${TMPDIR:-/tmp}/forprompt-google-services.XXXXXX")
  trap 'rm -f "$tmp_config"' EXIT HUP INT TERM
  if ! printf '%s' "$secret_payload" | base64 --decode > "$tmp_config"; then
    echo "::error::FIREBASE_GOOGLE_SERVICES_JSON_BASE64 is not valid Base64." >&2
    exit 1
  fi
  chmod 600 "$tmp_config"
  mv "$tmp_config" "$config_path"
elif [ ! -f "$config_path" ]; then
  echo "::error::Firebase Android configuration is required. Provide FIREBASE_GOOGLE_SERVICES_JSON_BASE64 or a repository app/google-services.json." >&2
  exit 1
fi

python3 - "$config_path" app/build.gradle.kts <<'PY'
import json
import re
import sys
from pathlib import Path

config_path = Path(sys.argv[1])
build_file = Path(sys.argv[2])
try:
    config = json.loads(config_path.read_text(encoding="utf-8"))
except (OSError, json.JSONDecodeError) as exc:
    raise SystemExit(f"Firebase Android config is not valid JSON: {exc}")

build_text = build_file.read_text(encoding="utf-8")
application_ids = re.findall(
    r'^\s*applicationId\s*=\s*"([^"]+)"', build_text, flags=re.MULTILINE
)
if len(application_ids) != 1:
    raise SystemExit(
        "Expected exactly one literal applicationId in app/build.gradle.kts; "
        f"found {len(application_ids)}."
    )
expected_application_id = application_ids[0]

project_info = config.get("project_info")
if not isinstance(project_info, dict) or not isinstance(
    project_info.get("project_id"), str
) or not project_info["project_id"]:
    raise SystemExit("Firebase Android config is missing project_info.project_id.")

clients = config.get("client")
if not isinstance(clients, list):
    raise SystemExit("Firebase Android config is missing the client array.")
matching_clients = [
    client
    for client in clients
    if isinstance(client, dict)
    and isinstance(client.get("client_info"), dict)
    and isinstance(client["client_info"].get("android_client_info"), dict)
    and client["client_info"]["android_client_info"].get("package_name")
    == expected_application_id
]
if not matching_clients:
    raise SystemExit(
        "Firebase Android config has no client matching applicationId "
        f"{expected_application_id}."
    )

client_info = matching_clients[0]["client_info"]
if not isinstance(client_info.get("mobilesdk_app_id"), str) or not client_info[
    "mobilesdk_app_id"
]:
    raise SystemExit("Firebase Android config is missing client_info.mobilesdk_app_id.")

api_keys = matching_clients[0].get("api_key")
if not isinstance(api_keys, list) or not any(
    isinstance(item, dict)
    and isinstance(item.get("current_key"), str)
    and item["current_key"]
    for item in api_keys
):
    raise SystemExit(
        "Firebase Android config has no current API key for the matching client."
    )

oauth_clients = matching_clients[0].get("oauth_client")
if not isinstance(oauth_clients, list) or not any(
    isinstance(item, dict)
    and item.get("client_type") == 3
    and isinstance(item.get("client_id"), str)
    and item["client_id"]
    for item in oauth_clients
):
    raise SystemExit(
        "Firebase Android config has no Web OAuth client (client_type 3); "
        "Google Sign-In resource default_web_client_id cannot be generated."
    )

print(
    "Firebase Android config validated for applicationId "
    f"{expected_application_id} (project {project_info['project_id']})."
)
PY
