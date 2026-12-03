#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
mkdir -p /workspace/.tools/downloads /workspace/.tools/gradle-home
verify_sha256() {
  python3 - "$1" "$2" <<'PY'
import hashlib, pathlib, sys
p=pathlib.Path(sys.argv[1])
with p.open('rb') as f:
    actual=hashlib.file_digest(f, 'sha256').hexdigest()
if actual != sys.argv[2]:
    raise SystemExit('SHA-256 incorrect : '+str(p))
print('SHA-256 vérifié : '+p.name)
PY
}
if [[ ! -x /workspace/.tools/jdk-25.0.5.0.3/bin/javac ]]; then
  curl -fSL --retry 2 https://download.oracle.com/java/25/archive/jdk-25.0.5.0.3_linux-x64_bin.tar.gz -o /workspace/.tools/downloads/jdk25.tar.gz
  # Pinned official versioned archive; both URL and full SHA-256 were verified.
  verify_sha256 /workspace/.tools/downloads/jdk25.tar.gz 6deafad80454d1f968105b1f582d89b8c2e88a5dfc98116a8226e0ec2fd5df8e
  tar -xzf /workspace/.tools/downloads/jdk25.tar.gz -C /workspace/.tools
fi
if [[ ! -x /workspace/.tools/gradle-9.8.2/bin/gradle ]]; then
  curl -fSL --retry 2 https://services.gradle.org/distributions/gradle-9.8.2-bin.zip -o /workspace/.tools/downloads/gradle-9.8.2-bin.zip
  verify_sha256 /workspace/.tools/downloads/gradle-9.8.2-bin.zip 21bd5da2de49b642904077f38c0efdc7778e92b3ed0889392dca61b97e389607
  unzip -q /workspace/.tools/downloads/gradle-9.8.2-bin.zip -d /workspace/.tools
fi
source tools/cloud-env.sh
if [[ "$("$JAVA_HOME/bin/javac" -version)" != 'javac 25.0.5.0.3' ]]; then
  printf '%s\n' 'Le JDK conservé ne correspond pas à la version attendue 25.0.5.0.3.' >&2
  exit 1
fi
nocturne_gradle_version=$(./gradlew --version)
if [[ "$nocturne_gradle_version" != *'Gradle 9.8.2'* ]]; then
  printf '%s\n' 'Le wrapper conservé ne correspond pas à Gradle 9.8.2.' >&2
  exit 1
fi
java -version
printf '%s\n' "$nocturne_gradle_version"
./gradlew engineTest
# The complete plugin build also needs the allowed Paper repository.
./gradlew build
