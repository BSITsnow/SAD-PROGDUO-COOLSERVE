#!/bin/sh
cd "$(dirname "$0")"
mkdir -p out
javac -encoding UTF-8 -d out src/coolserve/*.java || { echo "Compile failed. Install JDK 17+ (javac -version)."; exit 1; }
echo "Starting CoolServe... open http://localhost:8080"
java -cp out coolserve.Server 8080
