#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
jar=$(mktemp --suffix=.jar)
trap 'rm -f "$jar"' EXIT
kotlinc app/src/main/java/ru/epbloger/zaranee/domain/Schedule.kt tests/ScheduleTest.kt -include-runtime -d "$jar"
java -jar "$jar"
