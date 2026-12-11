#!/bin/bash
# Usage: ./run.sh [options]   (see ./run.sh --help)
cd "$(dirname "$0")"
java -Xmx1g -cp out com.dsa.analyzer.cli.Main "$@"
