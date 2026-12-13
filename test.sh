#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/test
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d build/test app/src/main/java/dev/smsm/aircue2/{Aacp,CallFlow}.java tests/jvm/PolicyTests.java
java -cp build/test dev.smsm.aircue2.PolicyTests
