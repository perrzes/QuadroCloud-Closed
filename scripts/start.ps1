$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
java -Xms256M -Xmx512M -XX:+UseZGC --sun-misc-unsafe-memory-access=allow --enable-native-access=ALL-UNNAMED -jar "$root\dist\quadrocloud.jar" @args
