#!/bin/zsh
set -euo pipefail

APP_DIR="${0:A:h:h}"
if [[ -z "${JAVA_HOME:-}" ]]; then
    if [[ -x /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home/bin/javac ]]; then
        export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
    fi
fi

TEST_BUILD="$(mktemp -d /tmp/l6-controller-tests.XXXXXXXX)"
trap 'rm -r -- "$TEST_BUILD"' EXIT

javac --release 8 -encoding UTF-8 -d "$TEST_BUILD" \
    "$APP_DIR/src/com/s3g/l6controller/L6Parameters.java" \
    "$APP_DIR/src/com/s3g/l6controller/MidiStreamParser.java" \
    "$APP_DIR/src/com/s3g/l6controller/L6Engine.java" \
    "$APP_DIR/tests/com/s3g/l6controller/L6CoreTest.java"
java -cp "$TEST_BUILD" com.s3g.l6controller.L6CoreTest
