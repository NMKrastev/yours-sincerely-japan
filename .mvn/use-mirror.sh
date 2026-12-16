#!/bin/sh
# Switches this copy of the project to Google's copy of Maven Central, for when Central refuses GitHub's machines
# (429 Too Many Requests). It changes the files Maven reads, so every later step uses the same address: Maven itself
# is looked for only under the address it came from. Used by .github/download-build-tools.sh and the Dockerfile.
set -eu
cd "$(dirname "$0")"
sed -i 's#https://repo.maven.apache.org/maven2#https://maven-central.storage-download.googleapis.com/maven2#' wrapper/maven-wrapper.properties
printf '%s\n' -s .mvn/mirror.xml > maven.config
