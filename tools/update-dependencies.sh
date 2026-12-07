#!/bin/sh
# Run on a Dependabot branch, before the pull request is merged: brings what Dependabot does not change in line with
# the new versions, and leaves the diff for a person to read and commit. No workflow writes to a pull request (#484,
# #574).
#
# Today that is the JavaFX jmods the packages are linked from: when src/packaging/javafx-jmods.sha256 lacks a line for
# javafx.version of pom.xml on Linux or Windows, it downloads both jmods and Gluon's .sha256 beside each, fails when a
# download does not match its published checksum, and writes the checksums to that file. They are trusted on first
# download from Gluon over HTTPS, cross-checked against Gluon's published .sha256; the review of the diff catches a
# change to an existing line or an unexpected file name.
#
# Usage: sh tools/update-dependencies.sh. Needs curl and sha256sum.
set -eu
cd "$(dirname "$0")/.."

fail() {
  echo "error: $*" >&2
  exit 1
}

sums=src/packaging/javafx-jmods.sha256
javafx=$(sed -n 's|^ *<javafx\.version>\([^<]*\)</javafx\.version> *$|\1|p' pom.xml)
printf '%s\n' "$javafx" | grep -Eqx '[0-9][0-9A-Za-z.+-]*' || fail "javafx.version in pom.xml is '$javafx'"

pattern=$(printf '%s' "$javafx" | sed 's/[.+]/\\&/g')
if grep -Eq "^[0-9a-f]{64}  openjfx-${pattern}_linux-x64_bin-jmods\.zip\$" "$sums" &&
  grep -Eq "^[0-9a-f]{64}  openjfx-${pattern}_windows-x64_bin-jmods\.zip\$" "$sums"; then
  echo "JavaFX $javafx: $sums already has its checksums"
  exit 0
fi

work=$(mktemp -d)
trap 'rm -rf -- "${work:?}"' EXIT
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
