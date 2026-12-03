#!/usr/bin/env bash
set -euo pipefail

# https://gradle.org/release-checksums/ — Gradle 8.11.1 binary distribution.
version=8.11.1
digest=f397b287023acdba1e9f6fc5ea72d22dd63669d59ed4a289a29b1a76eee151c6
dist_dir="$(mktemp -d)"
trap 'rm -r -- "$dist_dir"' EXIT
archive="$dist_dir/gradle.zip"
curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' \
  --connect-timeout 10 --max-time 180 \
  --output "$archive" "https://downloads.gradle.org/distributions/gradle-$version-bin.zip"
if command -v sha256sum >/dev/null; then
  printf '%s  %s\n' "$digest" "$archive" | sha256sum -c -
else
  printf '%s  %s\n' "$digest" "$archive" | shasum -a 256 -c -
fi
unzip -q "$archive" -d "$dist_dir"
"$dist_dir/gradle-$version/bin/gradle" --no-daemon "$@"
