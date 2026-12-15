#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/parser-tests
javac -encoding UTF-8 -d build/parser-tests app/src/main/java/cn/mint/tv/Playlist.java app/src/main/java/cn/mint/tv/NetworkProfile.java tests/PlaylistTest.java tests/NetworkProfileTest.java
java -cp build/parser-tests PlaylistTest tests/fixtures/sample-channels.txt

java -cp build/parser-tests NetworkProfileTest
