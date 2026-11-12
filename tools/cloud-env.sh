#!/usr/bin/env bash
# Source this file before Gradle commands in the managed cloud environment.
export JAVA_HOME=/workspace/.tools/jdk-25.0.5.0.3
export GRADLE_USER_HOME=/workspace/.tools/gradle-home
export PATH="$JAVA_HOME/bin:/workspace/.tools/gradle-9.8.2/bin:$PATH"
if [[ ! -x "$JAVA_HOME/bin/javac" ]]; then
  printf '%s\n' 'Java 25 absent : exécuter bash tools/setup-cloud.sh.' >&2
  return 1 2>/dev/null || exit 1
fi
# Retain the platform proxy, its credential injection, and full TLS verification.
if [[ -n "${HTTPS_PROXY:-}" ]]; then
  nocturne_proxy_options=$(python3 - <<'PY'
import os, urllib.parse
p=urllib.parse.urlsplit(os.environ['HTTPS_PROXY'])
if p.hostname and p.port:
    print(f'-Dhttps.proxyHost={p.hostname} -Dhttps.proxyPort={p.port} -Dhttp.proxyHost={p.hostname} -Dhttp.proxyPort={p.port}')
PY
)
  export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} $nocturne_proxy_options"
fi
if [[ -f /etc/ssl/certs/java/cacerts ]]; then
  export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts"
fi
unset nocturne_proxy_options
