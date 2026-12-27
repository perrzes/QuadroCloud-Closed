#!/usr/bin/env bash
set -eu
root="$(cd "$(dirname "$0")/.." && pwd)"
exec java -Xms256M -Xmx512M -XX:+UseZGC --sun-misc-unsafe-memory-access=allow --enable-native-access=ALL-UNNAMED -jar "$root/dist/quadrocloud.jar" "$@"
