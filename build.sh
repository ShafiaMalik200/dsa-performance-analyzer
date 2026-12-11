#!/bin/bash
# Compiles main + test sources into ./out (needs a JDK 17+ with javac on PATH)
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir out
javac -encoding UTF-8 -Xlint:all -sourcepath src/main/java:src/test/java -d out \
  src/main/java/com/dsa/analyzer/cli/Main.java src/main/java/com/dsa/analyzer/web/WebServer.java src/test/java/com/dsa/analyzer/SelfTests.java src/test/java/com/dsa/analyzer/WebTests.java
echo "Build OK -> out/"
