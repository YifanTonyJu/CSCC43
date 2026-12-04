#!/bin/sh
set -eu
cd "$(dirname "$0")"
mvn -q -Dmaven.test.skip=true package dependency:build-classpath -DincludeScope=runtime -Dmdep.outputFile=target/classpath.txt
exec java -cp "target/classes:$(cat target/classpath.txt)" Main
