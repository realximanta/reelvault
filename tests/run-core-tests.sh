#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
classes="$(mktemp -d)"
trap 'rm -r -- "$classes"' EXIT
src=app/src/main/java/com/ximanta/reelvault
sources=("$src/ReelLink.java" "$src/Mp4Copy.java" tests/CoreTests.java)
if command -v javac >/dev/null; then
  javac --release 8 -d "$classes" "${sources[@]}"
else
  # Some minimal runtimes ship the compiler module but omit javac and ct.sym.
  java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options \
    -d "$classes" "${sources[@]}"
fi
java -cp "$classes" com.ximanta.reelvault.CoreTests
