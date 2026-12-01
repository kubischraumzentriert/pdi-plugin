#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workspace_dir="$(cd "$repo_dir/.." && pwd)"
pdi_home="$workspace_dir/work/pdi-runtime/data-integration"
java_home="$workspace_dir/work/tools/java11"
maven="$workspace_dir/work/tools/maven/bin/mvn"
local_repo="$workspace_dir/work/m2"

"$java_home/bin/jar" cf "$workspace_dir/work/pdi-swt-compile.jar" \
  -C "$pdi_home/libswt/linux/x86_64" org

install_local_jar() {
  local group_id="$1" artifact_id="$2" version="$3" file_path="$4"
  JAVA_HOME="$java_home" "$maven" -q -Dmaven.repo.local="$local_repo" \
    install:install-file -Dfile="$file_path" -DgroupId="$group_id" \
    -DartifactId="$artifact_id" -Dversion="$version" -Dpackaging=jar -DgeneratePom=true
}

install_local_jar pentaho-kettle kettle-core 9.4.0.0-343 "$pdi_home/lib/kettle-core-9.4.0.0-343.jar"
install_local_jar pentaho-kettle kettle-engine 9.4.0.0-343 "$pdi_home/lib/kettle-engine-9.4.0.0-343.jar"
install_local_jar pentaho-kettle kettle-ui-swt 9.4.0.0-343 "$pdi_home/lib/kettle-ui-swt-9.4.0.0-343.jar"
install_local_jar org.eclipse.platform org.eclipse.swt 3.121.0 "$workspace_dir/work/pdi-swt-compile.jar"

JAVA_HOME="$java_home" "$maven" -f "$repo_dir/pom.xml" \
  -Dmaven.repo.local="$local_repo" -DskipTests package
