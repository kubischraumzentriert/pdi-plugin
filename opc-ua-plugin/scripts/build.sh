#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/.." && pwd)"
if [[ ! -d "$workspace_dir/work/pdi-runtime/data-integration" \
    && -d "$workspace_dir/../work/pdi-runtime/data-integration" ]]; then
  workspace_dir="$(cd "$workspace_dir/.." && pwd)"
fi
pdi_home="${PDI_HOME:-$workspace_dir/work/pdi-runtime/data-integration}"
java_home="${PDI_JAVA_HOME:-$workspace_dir/work/tools/java11}"
maven="${MAVEN_BIN:-$workspace_dir/work/tools/maven/bin/mvn}"
local_repo="${PDI_MAVEN_REPO:-$workspace_dir/work/m2}"

if [[ ! -x "$maven" ]]; then
  maven="$(command -v mvn || true)"
fi
if [[ ! -x "$maven" ]]; then
  echo "Maven not found. Set MAVEN_BIN to its executable." >&2
  exit 1
fi
if [[ ! -x "$java_home/bin/jar" ]]; then
  echo "JDK 11 not found. Set PDI_JAVA_HOME to a JDK 11 installation." >&2
  exit 1
fi
for required_jar in kettle-core kettle-engine kettle-ui-swt pentaho-encryption-support; do
  if [[ ! -f "$pdi_home/lib/${required_jar}-9.4.0.0-343.jar" ]]; then
    echo "PDI 9.4.0.0-343 not found under PDI_HOME=$pdi_home" >&2
    exit 1
  fi
done

work_dir="$workspace_dir/work"
mkdir -p "$work_dir" "$local_repo"
swt_dir="$pdi_home/libswt/linux/x86_64"
if [[ -d "$swt_dir/org" ]]; then
  swt_classes="$swt_dir"
else
  swt_jar="$swt_dir/swt.jar"
  if [[ ! -f "$swt_jar" ]]; then
    echo "Linux x86_64 SWT JAR not found at $swt_jar" >&2
    exit 1
  fi
  swt_classes="$work_dir/pdi-swt-classes"
  rm -rf "$swt_classes"
  mkdir -p "$swt_classes"
  (cd "$swt_classes" && "$java_home/bin/jar" xf "$swt_jar")
fi

"$java_home/bin/jar" cf "$work_dir/pdi-swt-compile.jar" -C "$swt_classes" org

install_local_jar() {
  local group_id="$1" artifact_id="$2" version="$3" file_path="$4"
  JAVA_HOME="$java_home" "$maven" -q -Dmaven.repo.local="$local_repo" \
    install:install-file -Dfile="$file_path" -DgroupId="$group_id" \
    -DartifactId="$artifact_id" -Dversion="$version" -Dpackaging=jar -DgeneratePom=true
}

install_local_jar pentaho-kettle kettle-core 9.4.0.0-343 "$pdi_home/lib/kettle-core-9.4.0.0-343.jar"
install_local_jar pentaho-kettle kettle-engine 9.4.0.0-343 "$pdi_home/lib/kettle-engine-9.4.0.0-343.jar"
install_local_jar pentaho-kettle metastore 9.4.0.0-343 "$pdi_home/lib/metastore-9.4.0.0-343.jar"
install_local_jar pentaho-kettle kettle-ui-swt 9.4.0.0-343 "$pdi_home/lib/kettle-ui-swt-9.4.0.0-343.jar"
install_local_jar pentaho-kettle pentaho-encryption-support 9.4.0.0-343 "$pdi_home/lib/pentaho-encryption-support-9.4.0.0-343.jar"
install_local_jar org.eclipse.platform org.eclipse.swt 3.121.0 "$work_dir/pdi-swt-compile.jar"

JAVA_HOME="$java_home" "$maven" -f "$repo_dir/pom.xml" \
  -Dmaven.repo.local="$local_repo" package
