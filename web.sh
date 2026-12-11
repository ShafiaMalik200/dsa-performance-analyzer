#!/bin/bash
cd "$(dirname "$0")"
[ -f out/com/dsa/analyzer/web/WebServer.class ] || ./build.sh
java -Xmx1g -cp out com.dsa.analyzer.web.WebServer "$@"
