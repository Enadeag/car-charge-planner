#!/bin/sh
# Run on a Dependabot branch, before the pull request is merged: brings what Dependabot does not change in line with
# the new versions, and leaves the diff for a person to read and commit. No workflow does this, on purpose: a person
# reads new checksums before they are trusted (#484, #574).
#
# Today that is the JavaFX jmods the packages are linked from: when javafx.version in pom.xml is not the version in
# src/packaging/javafx-jmods.sha256, it downloads both jmods (Linux and Windows) and Gluon's .sha256 beside each, fails
# when a download does not match its published checksum, and writes the checksums to that file.
#
# Usage: sh tools/update-dependencies.sh. Needs a JDK (for ./mvnw), curl and sha256sum.
set -eu
cd "$(dirname "$0")/.."

fail() {
  echo "error: $*" >&2
  exit 1
}

sums=src/packaging/javafx-jmods.sha256
javafx=$(./mvnw -B -q -N help:evaluate -Dexpression=javafx.version -DforceStdout) \
  || fail "./mvnw cannot read javafx.version from pom.xml"
printf '%s\n' "$javafx" | grep -Eqx '[0-9][0-9A-Za-z.+-]*' || fail "javafx.version in pom.xml is '$javafx'"

if grep -Fq "openjfx-${javafx}_" "$sums"; then
  echo "JavaFX $javafx: $sums already has its checksums"
  exit 0
fi

work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
new="$work/javafx-jmods.sha256"
for platform in linux-x64 windows-x64; do
  jmods="openjfx-${javafx}_${platform}_bin-jmods.zip"
  url="https://download2.gluonhq.com/openjfx/$javafx/$jmods"
  echo "downloading $url"
  curl -fsSL --proto '=https' -o "$work/$jmods" "$url" || fail "cannot download $url"
  curl -fsSL --proto '=https' -o "$work/$jmods.sha256" "$url.sha256" || fail "cannot download $url.sha256"
  published=$(grep -Eo '[0-9a-fA-F]{64}' "$work/$jmods.sha256" | head -n 1 | tr 'A-F' 'a-f')
  [ -n "$published" ] || fail "$url.sha256 holds no SHA-256"
  sum=$(sha256sum < "$work/$jmods")
  actual=${sum%% *}
  [ "$actual" = "$published" ] || fail "$jmods has SHA-256 $actual, but Gluon publishes $published: nothing written"
  printf '%s  %s\n' "$actual" "$jmods" >> "$new"
done
cp "$new" "$sums"
echo "JavaFX $javafx: wrote the checksums to $sums; read the diff (git diff $sums) before you commit it"
