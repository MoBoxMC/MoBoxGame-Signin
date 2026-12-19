#!/usr/bin/env bash
set -euo pipefail

jar_path="${1:-target/MoBoxGame-Signin.jar}"
if [[ ! -f "$jar_path" ]]; then
  echo "JAR not found: $jar_path" >&2
  exit 1
fi

entries="$(jar tf "$jar_path")"
for required in \
  plugin.yml \
  moboxgame/signin/config.yml \
  moboxgame/signin/messages.yml \
  moboxgame/signin/lib/sqlite-jdbc-3.34.0.jar; do
  if ! grep -qx "$required" <<<"$entries"; then
    echo "Required resource missing: $required" >&2
    exit 1
  fi
done

for forbidden in \
  '^org/bukkit/' \
  '^org/yaml/snakeyaml/' \
  '^org/moboxmc/MoBoxGame/Lib/' \
  '^org/moboxmc/MoBoxGame/Menu/' \
  '^org/moboxmc/MoBoxGame/Level/' \
  '^org/moboxmc/MoBoxGame/Points/' \
  '^org/sqlite/'; do
  if grep -q "$forbidden" <<<"$entries"; then
    echo "Forbidden dependency class found in plugin JAR: $forbidden" >&2
    exit 1
  fi
done

tmp_dir="$(mktemp -d)"
trap 'rm -rf "$tmp_dir"' EXIT
unzip -q "$jar_path" -d "$tmp_dir"

count=0
while IFS= read -r -d '' class_file; do
  major="$(javap -verbose "$class_file" | awk '/major version/ {print $3; exit}')"
  if [[ -z "$major" || "$major" -gt 52 ]]; then
    echo "Invalid Java 8 bytecode: $class_file major=$major" >&2
    exit 1
  fi
  count=$((count + 1))
done < <(find "$tmp_dir" -name '*.class' -print0)

nested="$tmp_dir/moboxgame/signin/lib/sqlite-jdbc-3.34.0.jar"
nested_dir="$tmp_dir/sqlite-classes"
mkdir -p "$nested_dir"
unzip -q "$nested" -d "$nested_dir"
nested_count=0
while IFS= read -r -d '' class_file; do
  major="$(javap -verbose "$class_file" | awk '/major version/ {print $3; exit}')"
  if [[ -z "$major" || "$major" -gt 52 ]]; then
    echo "Invalid Java 8 bytecode in embedded SQLite JDBC: $class_file major=$major" >&2
    exit 1
  fi
  nested_count=$((nested_count + 1))
done < <(find "$nested_dir" -name '*.class' -print0)

if [[ "$count" -eq 0 || "$nested_count" -eq 0 ]]; then
  echo "Class files missing from plugin JAR or embedded SQLite JAR" >&2
  exit 1
fi

echo "JAR compatibility check passed: $count plugin classes, $nested_count embedded SQLite classes, Java 8 bytecode, no forbidden dependencies"
