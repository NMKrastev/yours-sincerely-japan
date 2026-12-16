#!/usr/bin/env bash
# Downloads Maven and the libraries before the tests run, and compiles the code.
# Maven Central sometimes refuses GitHub's machines (429 Too Many Requests); then use Google's copy of it.
# The Dockerfile does the same for the image.
set -uo pipefail
cd "$(dirname "$0")/.."

# Runs one small test: Maven downloads the last pieces only when a test really runs.
prepare() {
    ./mvnw -B -q test -Dtest=TagsTest
}

prepare && exit 0

.mvn/use-mirror.sh
for wait in 0 30; do
    echo "That didn't work. Trying Google's copy of Maven Central in $wait seconds."
    sleep "$wait"
    prepare && exit 0
done
exit 1
